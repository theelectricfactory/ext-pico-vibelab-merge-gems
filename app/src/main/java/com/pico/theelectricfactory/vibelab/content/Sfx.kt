package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import androidx.annotation.RawRes
import com.pico.theelectricfactory.vibelab.R
import java.util.Collections

/**
 * The game's sounds: the effects, one of which follows the game continuously, and the background music.
 *
 * The effects are short, so they go through a [SoundPool], which decodes each once and can change a playing one's
 * volume: that is what lets the rolling sound follow how much the gems in the bowl are moving. None of it is spatial; it is a single bowl in front of the player.
 *
 * A sound asked for before it has finished loading is skipped, not queued: only the first instants are affected.
 * Everything runs on the main thread. [release] frees it all when the Stage closes.
 *
 * The player can turn the effects and the music off, each on its own, in the settings: [soundsOn] and
 * [musicEnabled] follow those switches, and take effect at once.
 *
 * The music is a playlist, not one loop: [TRACKS] play one after another, round from a track picked at random, and
 * each new game starts on the next one, so no game hears the same few bars over and over. Each knows how loud to
 * play so all of them sit at the same level.
 */
internal class Sfx(private val context: Context) {
    enum class Sound(@RawRes val res: Int) {
        TITLE_REVEAL(R.raw.sfx_title_reveal),
        START_PANEL(R.raw.sfx_start_panel),
        BOWL_APPEAR(R.raw.sfx_bowl_appear),
        NEW_GEM(R.raw.sfx_new_gem),
        RELEASE(R.raw.sfx_release),
        CANCEL(R.raw.sfx_cancel),
        BOWL_HIT(R.raw.sfx_bowl_hit),
        GEM_CLINK(R.raw.sfx_gem_clink),
        BOWL_ROLL(R.raw.sfx_bowl_roll),
        MERGE(R.raw.sfx_merge),
        MERGE_DIAMONDS(R.raw.sfx_merge_diamonds),
        COMBO(R.raw.sfx_combo),
        DISCOVERED(R.raw.sfx_discovered),
        OUT_OF_BOWL(R.raw.sfx_out_of_bowl),
        GAME_OVER(R.raw.sfx_game_over),
    }

    private val pool =
        SoundPool.Builder()
            .setMaxStreams(MAX_STREAMS)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()

    /** The pool's ids of the sounds that have finished loading. */
    private val loaded = Collections.synchronizedSet(mutableSetOf<Int>())

    private val ids: Map<Sound, Int>

    init {
        pool.setOnLoadCompleteListener { _, id, status -> if (status == 0) loaded += id }
        ids = Sound.entries.associateWith { pool.load(context, it.res, 1) }
    }

    /** One piece of the playlist: the file, and how much to turn it up or down to match the others. */
    private class Track(@RawRes val res: Int, val gain: Float)

    /** Which track is loaded; the next game, or the end of this one, moves on round the list. */
    private var trackIndex = (0 until TRACKS.size).random()
    private var track = TRACKS[trackIndex]
    private var music: MediaPlayer? = load(track)

    private fun load(next: Track): MediaPlayer? =
        MediaPlayer.create(context, next.res)?.apply {
            val volume = (MUSIC_VOLUME * next.gain).coerceAtMost(1f)
            setVolume(volume, volume)
            setOnCompletionListener { nextTrack(play = true) }
        }

    /** Moves on to the next track, from its start, and plays it if the music should be playing. */
    private fun nextTrack(play: Boolean) {
        music?.release()
        trackIndex = (trackIndex + 1) % TRACKS.size
        track = TRACKS[trackIndex]
        music = load(track)
        if (play && musicOn && musicEnabled && !inBackground) music?.start()
    }

    /** Whether the sound effects play. Turned off, the rolling sound stops at once; the rest are short and end. */
    var soundsOn = true
        set(value) {
            field = value
            if (!value) stopRolling()
        }

    /**
     * Whether the music plays. Turned off it pauses; turned back on it carries on where it was, if the game has
     * it playing at that moment.
     */
    var musicEnabled = true
        set(value) {
            field = value
            if (value) {
                if (musicOn && !inBackground) music?.apply { if (!isPlaying) start() }
            } else {
                music?.apply { if (isPlaying) pause() }
            }
        }

    /** Between [pause] and [resume]: the app is away, and nothing may start playing. */
    private var inBackground = false

    /** Plays [sound] once, at [volume] (0 to 1) and [rate], its speed and pitch (1 is as recorded). */
    fun play(sound: Sound, volume: Float = 1f, rate: Float = 1f) {
        if (!soundsOn) return
        val id = ids.getValue(sound)
        if (id !in loaded) return
        val level = volume.coerceIn(0f, 1f)
        pool.play(id, level, level, 1, 0, rate.coerceIn(MIN_RATE, MAX_RATE))
    }

    /** Starts [sound] looping at [volume]; returns its stream, or 0 if it isn't loaded yet. */
    private fun loop(sound: Sound, volume: Float): Int {
        val id = ids.getValue(sound)
        if (id !in loaded) return 0
        return pool.play(id, volume, volume, 2, -1, 1f)
    }

    /** The rolling sound while gems move in the bowl, or 0; and how loud it is, eased toward its target. */
    private var rollStream = 0
    private var rollVolume = 0f

    /**
     * How much the gems in the bowl are moving, 0 (all still) to 1 (a lot). Call it at a steady rate: the rolling
     * sound eases toward it, and stops altogether once everything has come to rest.
     */
    fun rolling(amount: Float) {
        if (!soundsOn) return
        val target = amount.coerceIn(0f, 1f) * ROLL_MAX_VOLUME
        rollVolume += (target - rollVolume) * ROLL_EASING
        if (rollVolume < ROLL_SILENT) {
            if (rollStream != 0) pool.stop(rollStream)
            rollStream = 0
            return
        }
        if (rollStream == 0) rollStream = loop(Sound.BOWL_ROLL, rollVolume)
        if (rollStream != 0) pool.setVolume(rollStream, rollVolume, rollVolume)
    }

    /** Whether the music should be playing: it is stopped at game over, and only paused while the app is away. */
    private var musicOn = false

    /**
     * Starts the background music on the next track of the playlist, from its beginning; if the music is switched
     * off, it is only cued up.
     */
    fun startMusic() {
        musicOn = true
        nextTrack(play = false)
        music?.apply { if (musicEnabled && !inBackground && !isPlaying) start() }
    }

    fun stopMusic() {
        musicOn = false
        music?.apply { if (isPlaying) pause() }
    }

    /**
     * Silences everything while the app is in the background or closed: the music pauses, and so does any effect
     * still ringing. The rolling loop stops for good; the game starts them again when it needs them.
     */
    fun pause() {
        inBackground = true
        stopRolling()
        pool.autoPause()
        music?.apply { if (isPlaying) pause() }
    }

    /** Back from [pause]: the music carries on where it was, unless the game had stopped it. */
    fun resume() {
        inBackground = false
        pool.autoResume()
        if (musicOn && musicEnabled) music?.start()
    }

    private fun stopRolling() {
        if (rollStream != 0) pool.stop(rollStream)
        rollStream = 0
        rollVolume = 0f
    }

    /** Frees every sound and the music. Call once, when the Stage closes. */
    fun release() {
        pool.release()
        music?.release()
    }

    private companion object {
        /** Enough for a burst of gems hitting each other at once, with the rolling loop going. */
        const val MAX_STREAMS = 12

        /** The range SoundPool accepts. */
        const val MIN_RATE = 0.5f
        const val MAX_RATE = 2f

        /** Under the effects, so they stay clear. */
        const val MUSIC_VOLUME = 0.45f

        /**
         * The playlist. The first is the game's original loop; the others were composed for it (instrumental,
         * 100 BPM, two minutes each). Gains bring each to the original's level (about -16 dBFS).
         */
        val TRACKS =
            listOf(
                Track(R.raw.music_background, gain = 1f),
                Track(R.raw.music_crystal_garden, gain = 2f),
                Track(R.raw.music_candy_pop, gain = 0.98f),
                Track(R.raw.music_starlight, gain = 0.79f),
            )

        /** The rolling sound: never loud, eased so it swells and fades rather than stepping. */
        const val ROLL_MAX_VOLUME = 0.55f
        const val ROLL_EASING = 0.35f
        const val ROLL_SILENT = 0.02f
    }
}
