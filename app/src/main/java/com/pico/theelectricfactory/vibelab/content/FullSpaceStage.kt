package com.pico.theelectricfactory.vibelab.content

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.OpacityControllerComponent
import com.pico.spatial.core.ecs.PhysicsVelocityComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.animation.AnimationPlaybackController
import com.pico.spatial.core.ecs.event.CollisionEvents
import com.pico.spatial.core.lifecycle.Cancellable
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.theelectricfactory.vibelab.game.Discoveries
import com.pico.theelectricfactory.vibelab.game.GemTier
import com.pico.theelectricfactory.vibelab.game.NextGem
import com.pico.theelectricfactory.vibelab.game.Notices
import com.pico.theelectricfactory.vibelab.game.Records
import com.pico.theelectricfactory.vibelab.game.Scoring
import com.pico.theelectricfactory.vibelab.game.noticeForFusion
import com.pico.theelectricfactory.vibelab.settings.AppLanguage
import com.pico.theelectricfactory.vibelab.settings.AppSettings
import com.pico.theelectricfactory.vibelab.settings.LIFT_HIGHEST
import com.pico.theelectricfactory.vibelab.settings.LIFT_LOWEST
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt
import kotlin.math.pow
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The whole app: the crystal bowl fixed in the room, with its physics body, the gem on the platform that the
 * player throws into it, the HUD beside it, and all the feedback around them. It is the default Stage, so
 * the app opens straight into full space and has nothing in shared space.
 *
 * It opens on the start screen: the 3D title building itself
 * up, then its tagline and the [StartPanel] coming in below it. The title loads before anything else, so the
 * intro starts as soon as it can. START fades all three out, and only then does the game appear: the bowl fades
 * in, the first gem comes to the platform and the HUD shows.
 *
 * A Stage has no boundary, so nothing here is clipped. Its coordinate origin is anchored when the Stage opens: the centre sits at the user's feet, +Y is
 * up, and **−Z is the direction the user was facing**, so these positions are absolute meters in the room
 * rather than offsets inside a window.
 *
 * The rules: two gems of one tier that touch fuse into the next, and score for it, more in a combo. A gem
 * that leaves the bowl, thrown wide or bounced out, costs its own points. If it falls out while the bowl is
 * full, the bowl has overflowed and the run is over. Bigger gems come to the platform as the score grows,
 * each announced with its card, and the cards and pop-ups of feedback never show two at a time.
 */
@Composable
fun FullSpaceStage() {
    // Cancelled when this leaves composition, which stops every loop and pending effect together.
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val density = LocalDensity.current
    val converter = LocalPhysicalLengthConverter.current

    val records = remember { Records(context) }
    val pointsArt = remember { PointsArt(context) }
    val scoring = remember { Scoring() }
    val discoveries = remember { Discoveries() }
    val notices = remember { Notices() }

    // The player's language and sound choices, kept between launches.
    val settings = remember { AppSettings(context) }

    // The sounds and the music, which plays from the start screen on; freed when the Stage goes away. They follow
    // the settings from the start, and every time a switch is flipped.
    val sfx = remember { Sfx(context).apply { soundsOn = settings.soundsOn; musicEnabled = settings.musicOn } }
    DisposableEffect(sfx) {
        sfx.startMusic()
        onDispose { sfx.release() }
    }
    // Leaving for the system's home closes the game rather than leaving it waiting in the background: the Stage
    // is the app's only container, so closing it closes the app, and opening it again starts from the title. The
    // sounds are silenced at once, since the Stage lives on for a moment after it is asked to close, and when the
    // app is closed from the menu bar; without that the music would go on playing over whatever comes next.
    val lifecycleOwner = LocalLifecycleOwner.current
    val navigator = LocalSpatialNavigator.current
    DisposableEffect(lifecycleOwner, sfx) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    sfx.pause()
                    scope.launch(Dispatchers.Main.immediate) { navigator.closeStage() }
                }
                Lifecycle.Event.ON_DESTROY -> sfx.pause()
                Lifecycle.Event.ON_RESUME -> sfx.resume()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // What the panels show. Compose state, so changing one redraws it.
    var score by remember { mutableIntStateOf(0) }

    // The settings panel or the exit question, when one is open, in front of the panels it hides.
    var modal by remember { mutableStateOf(Modal.NONE) }

    // EXIT: the Stage is the app's only container, so closing it closes the app. Silenced first, as on leaving
    // for the system's home.
    val exitApp = {
        modal = Modal.NONE
        sfx.pause()
        scope.launch(Dispatchers.Main.immediate) { navigator.closeStage() }
        Unit
    }
    var hintVisible by remember { mutableStateOf(true) }

    // Set when the bowl overflows, and cleared by REPLAY. While it is set the game-over panel replaces the HUD.
    var gameOver by remember { mutableStateOf<GameOverResult?>(null) }

    // The start screen. Whether the title has finished its intro, which brings the panel and tagline in; whether
    // START has been pressed, which fades the panel out; and whether the game has begun, once it is gone. The
    // title and tagline stay throughout, moving to the column beside the bowl once the game begins.
    var introDone by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var started by remember { mutableStateOf(false) }
    val panelShown by
        animateFloatAsState(
            if (introDone && !leaving && !started && modal == Modal.NONE) 1f else 0f,
            tween(FADE_MILLIS),
            label = "panel",
        )
    val taglineShown by animateFloatAsState(if (introDone) 1f else 0f, tween(FADE_MILLIS), label = "tagline")

    // The title, made inside `initial`, and the held intro that keeps it built; closed with the Stage.
    val title = remember {
        object {
            var entity: Entity? = null
            var intro: AnimationPlaybackController? = null
        }
    }
    DisposableEffect(title) { onDispose { title.intro?.close() } }

    // The game begins with START, starts over with the game-over panel's REPLAY, and goes back to the start
    // screen with BACK TO MENU; filled in inside `initial`, where the things to set up and reset exist.
    val actions =
        remember {
            object {
                var start: () -> Unit = {}
                var restart: () -> Unit = {}
                var backToMenu: () -> Unit = {}
                var applyLift: (Float) -> Unit = {}
            }
        }

    // START: fade the start screen out, then put the first gem on the platform.
    LaunchedEffect(leaving) {
        if (leaving) {
            delay(FADE_MILLIS.toLong())
            actions.start()
            started = true
        }
    }

    // The player's head in the Stage's coordinates, for everything that turns to face them.
    val viewer = remember { object { var head: Vector3? = null; var look: Vector3? = null } }

    // Where the player's head is, so the platform can follow. Only works in full space, which the Stage is.
    val hmdProvider = remember { HMDTrackingProvider() }
    DisposableEffect(hmdProvider) {
        hmdProvider.start()
        onDispose { hmdProvider.stop() }
    }

    // Event subscriptions made inside `initial`; they are cancelled when the Stage goes away.
    val subscriptions = remember { mutableListOf<Cancellable>() }
    DisposableEffect(subscriptions) { onDispose { subscriptions.forEach { it.cancel() } } }

    // The effects' textures and the gem model, shared and made inside `initial`; freed when the Stage goes away.
    val effects =
        remember {
            object {
                var fx: Fx? = null
                var gems: GemModel? = null
                var sky: Skybox? = null
                var gloss: GlossKit? = null
                var title: TitleShine? = null
            }
        }
    DisposableEffect(effects) {
        onDispose {
            effects.fx?.release()
            effects.gems?.release()
            effects.sky?.release()
            effects.gloss?.release()
        }
    }

    // The gradient sky paints itself in, or wipes itself away, when its switch is flipped: from where the player is
    // facing, round the sphere, behind its glowing edge. It is made inside `initial` and warmed up there (see below),
    // after which [skyReady] lets this run; a switch flipped half-way through turns it round from where it is.
    var skyReady by remember { mutableStateOf(false) }
    LaunchedEffect(settings.gameLift) { actions.applyLift(settings.gameLift) }

    // Turned on, the sky paints itself in at once from where the player faces, behind its glowing edge; turned off,
    // it wipes itself away the same way. Both start the moment the switch is flipped. Before its shader is warmed up
    // (the first 1.5 s), or when it was on from the last session, it is simply there, whole.
    LaunchedEffect(settings.skyOn, skyReady) {
        val sky = effects.sky ?: return@LaunchedEffect
        if (settings.skyOn) {
            if (!sky.entity.enabled || sky.reveal == 0f) sky.origin(facing(viewer.head))
            sky.entity.enabled = true
            if (skyReady && sky.reveal < 1f) sky.animateReveal(to = 1f, SKY_REVEAL_MILLIS) else sky.reveal = 1f
        } else if (skyReady) {
            sky.animateReveal(to = 0f, SKY_WIPE_MILLIS)
            sky.entity.enabled = false
        }
    }

    // Created inside `initial`, where the scene is available; the gesture below reads it from here.
    var thrower by remember { mutableStateOf<GemThrower?>(null) }

    SpatialView(
        modifier =
            Modifier.fillMaxSize().pointerInput(Unit) {
                detectSpatialDragGesture(
                    context = context,
                    // Only the gem on the platform can be grabbed.
                    targetedToEntity = TargetEntity.any { it.getName() == GemThrower.HELD_NAME },
                    onDragStart = { _, _ -> thrower?.onDragStart() },
                    onDragEnd = { thrower?.onRelease() },
                    onDragCancel = { thrower?.onCancel() },
                    onDrag = { thrower?.onDrag(it.dragAmount.x, it.dragAmount.y, it.dragAmount.z) },
                )
            },
        initial = { content, attachments ->
            gameLift = settings.gameLift
            // The title first, so its intro plays while the rest loads.
            val logo =
                loadTitle(TITLE_WIDTH).apply {
                    components[TransformComponent::class.java]?.setPosition(TITLE_POSITION)
                }
            // Its finish, in the gems' style, on before it is first drawn.
            val shine = TitleShine.load()?.takeIf { it.dress(logo) > 0 }
            content.addEntity(logo)
            // The lights in the title follow where the player looks: set from the head's loop below, when it turns.
            effects.title = shine
            title.entity = logo
            val intro = scope.async { logo.playIntro() }
            sfx.play(Sfx.Sound.TITLE_REVEAL)

            // The gradient sky round the player. Its shader is compiled the first time it is drawn, which would hitch
            // the frame it first paints in; so it is drawn now, while the title builds itself, with nothing of it
            // shown, and only then handed to the switch, which hides it again or, if the player has it on, paints it.
            Skybox(Skybox.loadMaterial()).also {
                effects.sky = it
                it.entity.enabled = true
                content.addEntity(it.entity)
                // On from the last session: there from the first frame.
                if (settings.skyOn) it.reveal = 1f
                scope.launch {
                    delay(SKY_WARM_UP_MILLIS)
                    skyReady = true
                }
            }

            // The bowl loads now but stays out of sight, and out of the physics, until START.
            val bowl =
                loadBowl().apply {
                    components[TransformComponent::class.java]?.setPosition(BOWL_BASE)
                    enabled = false
                    content.addEntity(this)
                }
            val gems = GemModel.load()
            effects.gems = gems
            // Every tier's stone drawn once, unseen, while the start screen is up, so none hitches its first frame.
            gems.warmUp(TITLE_POSITION).also { warmUp ->
                content.addEntity(warmUp)
                scope.launch {
                    delay(GEM_WARM_UP_MILLIS)
                    content.removeEntity(warmUp)
                }
            }
            val pedestal = loadPedestal()
            // The aiming kit's polished glass, drawn once unseen at the title like the stones, so it doesn't
            // hitch the first aim.
            val gloss = GlossKit.load()
            effects.gloss = gloss
            gloss?.bead(GLOSS_WARM_UP_SIZE)?.also { warmUp ->
                warmUp.components[TransformComponent::class.java]?.setPosition(TITLE_POSITION)
                content.addEntity(warmUp)
                scope.launch {
                    delay(GEM_WARM_UP_MILLIS)
                    content.removeEntity(warmUp)
                }
            }

            // The panels that turn to face the player, where each is placed.
            // Each panel's place is kept as a function of the game's height, so moving the game moves them too.
            val anchors = mutableListOf<Pair<Entity, () -> Vector3>>()
            fun place(id: String, at: () -> Vector3): Entity? =
                attachments.entity(id = id)?.apply {
                    components[TransformComponent::class.java]?.setPosition(at())
                    content.addEntity(this)
                    anchors += this to at
                }
            // In play the UI stands in a column to the bowl's right: the
            // title and tagline at the top, the score under them and BACK TO MENU under that. At game over the
            // game-over panel takes the score's place, under the title and tagline as on the start screen. The
            // feedback cards' slot is over the bowl, and a new gem's card moves to where that gem turned up. The
            // hint card floats under the gem it explains; it is moved there every frame below, with the platform.
            val hud = place(HUD_ID) { HUD_POSITION }
            val menuButton =
                place(MENU_ID) { MENU_POSITION }?.apply {
                    // Drawn smaller than the kit's button, beside the smaller score panel.
                    components[TransformComponent::class.java]?.setScaleVector(Vector3(MENU_BUTTON_SCALE))
                }
            val gameOverPanel = place(GAME_OVER_ID) { GAME_OVER_POSITION }
            val hintPanel = place(HINT_ID) { NOTICE_POSITION }
            val startPanel = place(START_PANEL_ID) { START_PANEL_POSITION }
            val tagline = place(TAGLINE_ID) { TAGLINE_POSITION }
            // The settings and exit buttons, always there under the panel showing, and what they open.
            val toolbar =
                place(TOOLBAR_ID) { START_TOOLBAR_POSITION }?.apply {
                    components[TransformComponent::class.java]?.setScaleVector(Vector3(TOOLBAR_SCALE))
                }
            // One panel for both, since they never show together: every attachment panel is a view of its own.
            val modalPanel =
                place(MODAL_ID) { START_MODAL_POSITION }?.apply {
                    components[TransformComponent::class.java]?.setScaleVector(Vector3(MODAL_SCALE))
                }
            val facingPanels = listOfNotNull(hud, menuButton, gameOverPanel, hintPanel, startPanel, tagline, logo, toolbar, modalPanel)

            // Where the title, tagline and buttons go on each screen, how big the title is drawn there, and where
            // the settings or the exit question open.
            class Layout(val title: Vector3, val titleScale: Float, val tagline: Vector3, val toolbar: Vector3, val modal: Vector3)
            // Built when asked for, as the places follow the game's height.
            fun startLayout() = Layout(TITLE_POSITION, 1f, TAGLINE_POSITION, START_TOOLBAR_POSITION, START_MODAL_POSITION)
            fun playLayout() = Layout(PLAY_TITLE_POSITION, SIDE_TITLE_SCALE, PLAY_TAGLINE_POSITION, PLAY_TOOLBAR_POSITION, PLAY_MODAL_POSITION)
            fun gameOverLayout() =
                Layout(GAME_OVER_TITLE_POSITION, SIDE_TITLE_SCALE, GAME_OVER_TAGLINE_POSITION, GAME_OVER_TOOLBAR_POSITION, GAME_OVER_MODAL_POSITION)
            fun currentLayout() = if (!started) startLayout() else if (gameOver != null) gameOverLayout() else playLayout()
            // Eases the title, tagline and buttons a step toward this screen's places: a glide, not a jump. The
            // settings and exit panels are only ever seen still, so they go straight to theirs.
            // Each piece moves only while it is still on its way: once there, nothing is set again.
            fun glideLayout() {
                val target = currentLayout()
                logo.components[TransformComponent::class.java]?.apply {
                    if (position.distanceTo(target.title) > SETTLED_METERS) setPosition(position.approach(target.title))
                    if (abs(scaleVector.x - target.titleScale) > SETTLED_SCALE) {
                        setScaleVector(scaleVector.approach(Vector3(target.titleScale)))
                    }
                }
                tagline?.components?.get(TransformComponent::class.java)?.apply {
                    if (position.distanceTo(target.tagline) > SETTLED_METERS) setPosition(position.approach(target.tagline))
                }
                toolbar?.components?.get(TransformComponent::class.java)?.apply {
                    if (position.distanceTo(target.toolbar) > SETTLED_METERS) setPosition(position.approach(target.toolbar))
                }
                modalPanel?.components?.get(TransformComponent::class.java)?.apply {
                    if (position.distanceTo(target.modal) > SETTLED_METERS) setPosition(target.modal)
                }
            }

            val fx =
                Fx(
                    scope = scope,
                    addEntity = { content.addEntity(it) },
                    removeEntity = { content.removeEntity(it) },
                    viewer = { viewer.head },
                )
            effects.fx = fx

            // Every gem in play, so two of the same tier that touch can be told apart from anything else.
            val field = GemField(model = gems, addEntity = { content.addEntity(it) }, removeEntity = { content.removeEntity(it) })

            // How many of the smallest tiers can come to the platform; it only ever grows during a run.
            var throwable = 1
            // The best gem this run has had in play by throwing; fusions keep their own count in [scoring].
            var thrownHighest = GemTier.ROSE_QUARTZ
            // The record to beat this run, and whether beating it has been announced.
            var bestAtStart = records.bestScore
            var recordAnnounced = false

            // The feedback card showing, as an effect sprite: which turn of the line it is, and how to take it
            // down early. Each card's picture is read once and kept.
            var shownSerial = 0
            var hideCard: (() -> Unit)? = null
            // Each card's picture is read in the app's language, as some have words in them, and kept per language.
            val cardImages = mutableMapOf<Pair<AppLanguage, Int>, Bitmap>()
            fun showCard(current: Notices.Notice, at: Vector3, millis: Long = Notices.SHOW_MILLIS) {
                val art = artFor(current)
                val language = settings.language
                val image =
                    cardImages.getOrPut(language to art) {
                        BitmapFactory.decodeResource(context.resourcesFor(language), art)
                    }
                hideCard?.invoke()
                // Its height is the picture's own, in the kit's pixels: a language's version may be cut to another size.
                hideCard = fx.showCard(image, at, converter.dpToLength(image.height.designDp, LengthUnit.Meters), millis)
            }

            // Where each new gem turned up, so its card can show there when its turn in the line comes.
            val newGemSpots = mutableMapOf<GemTier, Vector3>()

            // A gem has turned up at [at], on the platform or out of a merge: the first time this run, its card,
            // floating just above it. Never lower than over the rim, where a panel would hide the bowl's glass.
            fun announce(tier: GemTier, at: Vector3) {
                if (!discoveries.discover(tier)) return
                newGemSpots[tier] = Vector3(at.x, maxOf(at.y + NEW_GEM_CARD_LIFT, RIM_Y + NEW_GEM_CARD_ABOVE_RIM), at.z)
                notices.post(Notices.Notice.NewGem(tier))
            }

            val newThrower =
                GemThrower(
                    scope = scope,
                    bowlBase = { BOWL_BASE },
                    addEntity = { content.addEntity(it) },
                    canSpawn = { gameOver == null },
                    pxToMeters = { px -> with(density) { converter.dpToLength(px.toDp(), LengthUnit.Meters) } },
                    onThrown = { gem, tier ->
                        field.add(gem, tier)
                        if (tier > thrownHighest) thrownHighest = tier
                        hintVisible = false
                    },
                    removeEntity = { content.removeEntity(it) },
                    fx = fx,
                    throwableTiers = { throwable },
                    onReady = { tier, at -> announce(tier, at) },
                    gems = gems,
                    platform = pedestal,
                    gloss = gloss,
                    sfx = sfx,
                )
            thrower = newThrower

            // The game moved up or down (the toolbar's arrows): everything already placed moves by the difference
            // at once — the bowl, the gems in it, the flower and its gem, every panel — and the moving panels go
            // straight to their places on this screen.
            actions.applyLift = { lift ->
                val rise = lift - gameLift
                if (rise != 0f) {
                    gameLift = lift
                    bowl.components[TransformComponent::class.java]?.setPosition(BOWL_BASE)
                    field.shiftUp(rise)
                    newThrower.relayout()
                    for ((panel, at) in anchors) panel.components[TransformComponent::class.java]?.setPosition(at())
                    val target = currentLayout()
                    logo.components[TransformComponent::class.java]?.setPosition(target.title)
                    tagline?.components?.get(TransformComponent::class.java)?.setPosition(target.tagline)
                    toolbar?.components?.get(TransformComponent::class.java)?.setPosition(target.toolbar)
                    modalPanel?.components?.get(TransformComponent::class.java)?.setPosition(target.modal)
                }
            }
            actions.start = {
                sfx.play(Sfx.Sound.BOWL_APPEAR)
                scope.launch { bowl.fadeIn(FADE_MILLIS) }
                newThrower.setUp()
            }

            // Shows a floating score at [at]: an effect sprite, so it hides nothing behind it. It starts just
            // above the rim at the lowest, where it can't be lost among the gems.
            fun showPoints(at: Vector3, points: Int) {
                val (image, height) = pointsArt.draw(points)
                fx.playImage(
                    image,
                    Vector3(at.x, maxOf(at.y + POINTS_LIFT, RIM_Y + POINTS_ABOVE_RIM), at.z),
                    height,
                    POINTS_MILLIS,
                    POINTS_RISE,
                )
            }

            // After the score changes: open the next gems to throw, and say so when the record falls.
            fun onScoreChanged() {
                score = scoring.score
                val opened = NextGem.throwableTiers(score)
                if (opened > throwable) {
                    throwable = opened
                }
                if (!recordAnnounced && bestAtStart > 0 && score > bestAtStart) {
                    recordAnnounced = true
                    notices.post(Notices.Notice.NewRecord)
                    fx.burst(NOTICE_POSITION)
                }
            }

            fun endRun() {
                val fused = scoring.highest
                val highest = if (fused != null && fused > thrownHighest) fused else thrownHighest
                val isRecord = records.recordRun(scoring.score, highest)
                newThrower.stop()
                notices.clear()
                hideCard?.invoke()
                // The music stops, so the game-over sound plays on its own.
                sfx.stopMusic()
                sfx.play(Sfx.Sound.GAME_OVER)
                gameOver = GameOverResult(scoring.score, records.bestScore, highest, isRecord)
            }

            // Clears the run: the score, what has been discovered, the gems in the bowl and the cards.
            fun clearRun() {
                scoring.reset()
                discoveries.reset()
                notices.clear()
                field.clear()
                throwable = 1
                thrownHighest = GemTier.ROSE_QUARTZ
                bestAtStart = records.bestScore
                recordAnnounced = false
                score = 0
                hideCard?.invoke()
                hintVisible = true
                gameOver = null
            }

            actions.restart = {
                clearRun()
                newThrower.reset()
                sfx.startMusic()
            }

            // BACK TO MENU: the run is dropped, the game put away, and the start screen comes back without the
            // intro; START begins a fresh run.
            actions.backToMenu = {
                clearRun()
                newThrower.tearDown()
                scope.launch { bowl.fadeOut(FADE_MILLIS) }
                started = false
                leaving = false
            }

            // The physics engine reports each touch as a pair of entities, from inside the frame it is drawing,
            // while it holds the frame scheduler's lock. The report must not wake a coroutine from there: that
            // needs Compose's dispatcher lock, which a coroutine coming out of a delay may hold while it waits
            // for the frame scheduler, and the two would then wait on each other forever. So
            // the report only drops the pair in a lock-free queue, and the loop below empties it every frame.
            class Touch(val first: Entity, val second: Entity, val impulse: Float)
            val touches = ConcurrentLinkedQueue<Touch>()
            subscriptions +=
                content.subscribe(CollisionEvents.Enter::class.java) { collision ->
                    val first = collision.entityA
                    val second = collision.entityB
                    if (first != null && second != null) touches.add(Touch(first, second, collision.impulse.length()))
                }

            // When each gem last made a sound by touching something, so a gem settling and jostling doesn't rattle.
            val lastClink = mutableMapOf<Long, Long>()

            // A touch that didn't fuse anything: a gem hitting the bowl's glass, or two gems knocking together, as
            // loud as it was hard. How hard is the change of speed the hit gave the gem; if the engine didn't
            // report the push, the gem's own speed stands in for it. Bigger gems ring lower.
            fun clink(touch: Touch, now: Long) {
                val firstTier = field.tierOf(touch.first)
                val secondTier = field.tierOf(touch.second)
                val (gem, tier) =
                    when {
                        firstTier != null -> touch.first to firstTier
                        secondTier != null -> touch.second to secondTier
                        else -> return
                    }
                if (now - (lastClink[gem.id] ?: 0L) < CLINK_GAP_MILLIS) return
                val speed =
                    if (touch.impulse > 0f) touch.impulse / tier.massKg
                    else gem.components[PhysicsVelocityComponent::class.java]?.linearVelocity?.length() ?: 0f
                val volume = (speed - CLINK_MIN_SPEED) / (CLINK_FULL_SPEED - CLINK_MIN_SPEED)
                if (volume <= 0f) return
                lastClink[gem.id] = now
                val rate = (CLINK_REFERENCE_SIZE / tier.sizeMeters).pow(CLINK_PITCH_BY_SIZE)
                val bothGems = firstTier != null && secondTier != null
                sfx.play(if (bothGems) Sfx.Sound.GEM_CLINK else Sfx.Sound.BOWL_HIT, volume, rate)
            }

            // Fusions, and the feedback line: about once a frame.
            scope.launch {
                while (isActive) {
                    val now = SystemClock.uptimeMillis()
                    while (true) {
                        val touch = touches.poll() ?: break
                        // After the run is over, what is left in the bowl scores nothing.
                        if (gameOver != null) continue
                        val fusion = field.fuse(touch.first, touch.second)
                        if (fusion == null) {
                            clink(touch, now)
                            continue
                        }
                        lastClink.remove(touch.first.id)
                        lastClink.remove(touch.second.id)
                        val award = scoring.onFusion(fusion.from, now)
                        sfx.play(if (fusion.created == null) Sfx.Sound.MERGE_DIAMONDS else Sfx.Sound.MERGE)
                        fx.merge(fusion.at)
                        if (fusion.created == null) fx.burst(fusion.at)
                        if (award.chain >= Scoring.LONG_CHAIN) fx.flame(fusion.at)
                        showPoints(fusion.at, award.points)
                        notices.post(noticeForFusion(award.chain, fusion.created))
                        fusion.created?.let { announce(it, fusion.at) }
                        onScoreChanged()
                    }
                    if (gameOver == null) {
                        scoring.finishedLongChain(now)?.let { notices.post(Notices.Notice.Brilliant) }
                        val current = notices.current(now)
                        if (current != null && notices.serial != shownSerial) {
                            shownSerial = notices.serial
                            // A new gem's card shows where the gem turned up; every other card in the usual slot.
                            val spot = (current as? Notices.Notice.NewGem)?.let { newGemSpots[it.tier] } ?: NOTICE_POSITION
                            showCard(current, spot)
                            if (current is Notices.Notice.NewGem) fx.sparkles(spot)
                            soundFor(current)?.let { sfx.play(it) }
                        }
                    }
                    glideLayout()
                    // The hint card goes along with the gem as the platform glides, just under it.
                    hintPanel?.components?.get(TransformComponent::class.java)?.apply {
                        val spot = newThrower.besideGem(right = 0f, up = -HINT_BELOW_GEM, toward = HINT_TOWARD_PLAYER)
                        if (position.distanceTo(spot) > SETTLED_METERS) setPosition(spot)
                    }
                    delay(TOUCH_POLL_MS)
                }
            }

            // Glints: every so often light catches a facet, on the gem waiting on the flower or one in the bowl.
            scope.launch {
                val random = Random(GLINT_SEED)
                while (isActive) {
                    delay(GLINT_MIN_MILLIS + random.nextLong(GLINT_EXTRA_MILLIS))
                    if (!started || gameOver != null) continue
                    val gem = if (random.nextFloat() < GLINT_ON_WAITING) newThrower.waitingGem else field.gemAt(random.nextFloat())
                    gem?.let { (at, width) -> fx.glint(at, width, random) }
                }
            }

            // Gems leaving the bowl.
            scope.launch {
                while (isActive) {
                    if (gameOver == null) {
                        // A gem below the bowl's base has left it, thrown wide or bounced out. Only one that had
                        // been inside can overflow it; a throw that never got in just costs its points.
                        val departures = field.removeOutOfBowl { it.isOutOfBowl() }
                        if (departures.isNotEmpty()) {
                            val overflowed = departures.any { it.wasInBowl }
                            if (overflowed && field.isFull(RIM_Y, BOWL_BASE.x, BOWL_BASE.z, BOWL_RIM_RADIUS)) {
                                endRun()
                            } else {
                                for (departure in departures) {
                                    val taken = scoring.penalize(departure.tier)
                                    fx.shards(departure.at)
                                    sfx.play(Sfx.Sound.OUT_OF_BOWL)
                                    if (taken > 0) showPoints(departure.at, -taken)
                                    notices.post(Notices.Notice.OutOfBowl)
                                }
                                onScoreChanged()
                            }
                        }
                        val rolled = field.trackMotion(RIM_Y, BOWL_BASE.x, BOWL_BASE.z, BOWL_RIM_RADIUS, ROLLING_LIMIT)
                        sfx.rolling(rolled / FULL_ROLL)
                    } else {
                        sfx.rolling(0f)
                    }
                    delay(WATCH_INTERVAL_MS)
                }
            }

            // The HMD's pose comes in the tracking system's global space; this entity, sitting at the scene's
            // origin with no turn or scale, is only here to convert it into the Stage's coordinates.
            val sceneFrame = Entity().apply { setName("SceneFrame") }
            content.addEntity(sceneFrame)

            // The player's head: the platform follows it, every panel turns toward it, and the lights in the title
            // and the aiming kit follow where it looks. Each only when the head has really moved or turned: setting
            // the same transform or shader parameter again every reading costs the main thread for nothing.
            scope.launch {
                var facedFrom: Vector3? = null
                var litFrom: Vector3? = null
                while (isActive) {
                    val raw = hmdProvider.latestData.hmdPose.position
                    // Until the first real reading the provider reports the origin; that isn't the player.
                    val hasReading = raw.x != 0f || raw.y != 0f || raw.z != 0f
                    if (hasReading) {
                        val head = sceneFrame.convertPositionFrom(raw, null)
                        viewer.head = head
                        val look =
                            sceneFrame.convertRotationFrom(hmdProvider.latestData.hmdPose.rotation, null).rotateVector(LOOK_AHEAD)
                        viewer.look = look
                        newThrower.follow(head.x, head.z)
                        if (facedFrom.let { it == null || it.distanceTo(head) > FACE_MOVE_METERS }) {
                            for (panel in facingPanels) panel.turnToward(head)
                            facedFrom = head
                        }
                        if (litFrom.let { it == null || it.distanceTo(look) > LOOK_TURN }) {
                            effects.title?.lookAt(look)
                            effects.gloss?.lookAt(look)
                            litFrom = look
                        }
                    }
                    delay(HEAD_POLL_MS)
                }
            }

            // START comes in once the title is built; by then everything above is loaded, so it can start.
            scope.launch {
                title.intro = intro.await()
                introDone = true
                sfx.play(Sfx.Sound.START_PANEL)
            }
        },
        attachments = {
            AttachmentPanel(id = TAGLINE_ID) {
                if (taglineShown > 0f) {
                    ProvideAppUi(settings.language, settings.soundsOn) {
                        Box(modifier = Modifier.graphicsLayer { alpha = taglineShown }) { TaglinePanel() }
                    }
                }
            }
            AttachmentPanel(id = START_PANEL_ID) {
                if (panelShown > 0f) ProvideAppUi(settings.language, settings.soundsOn) {
                    Box(
                        modifier =
                            Modifier.graphicsLayer {
                                alpha = panelShown
                                val scale = PANEL_POP_FROM + (1f - PANEL_POP_FROM) * panelShown
                                scaleX = scale
                                scaleY = scale
                            }
                    ) {
                        StartPanel(onStart = { leaving = true })
                    }
                }
            }
            AttachmentPanel(id = GAME_OVER_ID) {
                val result = gameOver
                if (result != null && modal == Modal.NONE) ProvideAppUi(settings.language, settings.soundsOn) {
                    GameOverPanel(
                        score = result.score,
                        bestScore = result.bestScore,
                        topGem = result.topGem,
                        isNewRecord = result.isNewRecord,
                        onReplay = { actions.restart() },
                    )
                }
            }
            AttachmentPanel(id = HUD_ID) {
                if (started && gameOver == null && modal == Modal.NONE) {
                    ProvideAppUi(settings.language, settings.soundsOn) { HudPanel(score = score) }
                }
            }
            // BACK TO MENU stays while the settings or the exit question is open: it stands below them, uncovered.
            AttachmentPanel(id = MENU_ID) {
                if (started && gameOver == null) ProvideAppUi(settings.language, settings.soundsOn) {
                    MenuButtonPanel(onBackToMenu = { actions.backToMenu() })
                }
            }
            AttachmentPanel(id = HINT_ID) {
                ProvideAppUi(settings.language, settings.soundsOn) { HintCard(started && hintVisible && gameOver == null) }
            }
            AttachmentPanel(id = TOOLBAR_ID) {
                ProvideAppUi(settings.language, settings.soundsOn) {
                    ToolbarPanel(
                        onSettings = { modal = if (modal == Modal.SETTINGS) Modal.NONE else Modal.SETTINGS },
                        onExit = { modal = if (modal == Modal.EXIT) Modal.NONE else Modal.EXIT },
                        onRaise = { settings.changeGameLift(+1) },
                        onLower = { settings.changeGameLift(-1) },
                        canRaise = settings.gameLift < LIFT_HIGHEST,
                        canLower = settings.gameLift > LIFT_LOWEST,
                    )
                }
            }
            AttachmentPanel(id = MODAL_ID) {
                if (modal == Modal.SETTINGS) ProvideAppUi(settings.language, settings.soundsOn) {
                    SettingsPanel(
                        language = settings.language,
                        soundsOn = settings.soundsOn,
                        musicOn = settings.musicOn,
                        skyOn = settings.skyOn,
                        onLanguage = { settings.changeLanguage(it) },
                        onSounds = {
                            settings.changeSounds(it)
                            sfx.soundsOn = it
                        },
                        onMusic = {
                            settings.changeMusic(it)
                            sfx.musicEnabled = it
                        },
                        onSky = { settings.changeSky(it) },
                        onDone = { modal = Modal.NONE },
                    )
                }
                if (modal == Modal.EXIT) ProvideAppUi(settings.language, settings.soundsOn) {
                    ExitDialog(onExit = exitApp, onCancel = { modal = Modal.NONE })
                }
            }
        },
    )
}

/**
 * Moves the sky's reveal to [to], starting at once: [millis] for the whole way (part of the way takes its share),
 * easing in and out gently.
 */
private suspend fun Skybox.animateReveal(to: Float, millis: Int) {
    val from = reveal
    val duration = (abs(to - from) * millis).toLong()
    if (duration == 0L) {
        reveal = to
        return
    }
    val start = SystemClock.uptimeMillis()
    while (true) {
        val t = ((SystemClock.uptimeMillis() - start).toFloat() / duration).coerceAtMost(1f)
        // Smootherstep: it starts and settles more gently than smoothstep, with no jolt at either end.
        val eased = t * t * t * (t * (t * 6f - 15f) + 10f)
        reveal = from + (to - from) * eased
        if (t >= 1f) break
        delay(FADE_FRAME_MILLIS)
    }
}

/**
 * The way the player is facing, as a direction from the sky's centre: from their head toward the bowl, level with
 * the horizon. Straight ahead of where the Stage opened until the head's first reading.
 */
private fun facing(head: Vector3?): Vector3 {
    val dx = BOWL_BASE.x - (head?.x ?: 0f)
    val dz = BOWL_BASE.z - (head?.z ?: 0f)
    val length = sqrt(dx * dx + dz * dz)
    return if (length < 0.01f) Vector3(0f, 0f, -1f) else Vector3(dx / length, 0f, dz / length)
}

/** Shows this entity, fading it in over [millis]. */
private suspend fun Entity.fadeIn(millis: Int) {
    components.set(OpacityControllerComponent(0f))
    enabled = true
    val start = SystemClock.uptimeMillis()
    while (true) {
        val t = ((SystemClock.uptimeMillis() - start).toFloat() / millis).coerceAtMost(1f)
        components.set(OpacityControllerComponent(t))
        if (t >= 1f) break
        delay(FADE_FRAME_MILLIS)
    }
}

/** Fades this entity out over [millis], then hides it. */
private suspend fun Entity.fadeOut(millis: Int) {
    val start = SystemClock.uptimeMillis()
    while (true) {
        val t = ((SystemClock.uptimeMillis() - start).toFloat() / millis).coerceAtMost(1f)
        components.set(OpacityControllerComponent(1f - t))
        if (t >= 1f) break
        delay(FADE_FRAME_MILLIS)
    }
    enabled = false
}

/** A step of the way from here to [target]: a share each frame, so whatever moves this glides and settles. */
private fun Vector3.distanceTo(other: Vector3): Float {
    val dx = x - other.x
    val dy = y - other.y
    val dz = z - other.z
    return sqrt(dx * dx + dy * dy + dz * dz)
}

/** Closer than this, a gliding panel is where it should be, and is left alone. */
private const val SETTLED_METERS = 0.0005f
private const val SETTLED_SCALE = 0.001f

/** How far the head has to move before the panels turn to face it again, and how far it has to turn (as the change in
 * its unit forward vector) before the lights in the title and the aiming kit follow. */
private const val FACE_MOVE_METERS = 0.005f
private const val LOOK_TURN = 0.005f

private fun Vector3.approach(target: Vector3): Vector3 =
    Vector3(x + (target.x - x) * LAYOUT_GLIDE, y + (target.y - y) * LAYOUT_GLIDE, z + (target.z - z) * LAYOUT_GLIDE)

private fun Entity.isOutOfBowl(): Boolean {
    val y = components[TransformComponent::class.java]?.position?.y ?: return false
    return y < BOWL_BASE.y - OUT_OF_BOWL_MARGIN
}

/** Turns this panel round the vertical so its front faces [head]. Panels face +Z before turning. */
private fun Entity.turnToward(head: Vector3) {
    val transform = components[TransformComponent::class.java] ?: return
    val at = transform.position
    transform.setQuaternion(Quat(Vector3(0f, 1f, 0f), atan2(head.x - at.x, head.z - at.z)))
}

/** The panel open in front of the others, if any. */
private enum class Modal { NONE, SETTINGS, EXIT }

/** What the game-over panel shows: the run's [score], the [bestScore] ever, the run's [topGem]. */
private class GameOverResult(val score: Int, val bestScore: Int, val topGem: GemTier, val isNewRecord: Boolean)

/**
 * The centre of the bowl's base: about 1.4 m in front of where the user stood when the Stage opened,
 * with the 14 cm bowl's middle at waist height.
 */
private val BOWL_BASE get() = Vector3(0f, BOWL_BASE_Y + gameLift, -1.4f)
private const val BOWL_BASE_Y = 0.78f

/**
 * How far the player has moved the game up or down (the settings' `gameLift`), in meters. Everything placed from
 * [BOWL_BASE] follows it: the bowl, the flower, the panels. Set from the settings before anything is placed, and
 * changed by the toolbar's arrows, which move everything already in the scene by the difference.
 */
private var gameLift = 0f

/** The rim: the bowl is 14 cm tall, with an inner radius a little under its 25 cm outer one. */
private val RIM_Y get() = BOWL_BASE.y + 0.14f
private const val BOWL_RIM_RADIUS = 0.23f

private const val HUD_ID = "hud"
private const val GAME_OVER_ID = "game_over"
private const val HINT_ID = "hint"
private const val MENU_ID = "menu"
private const val START_PANEL_ID = "start_panel"
private const val TAGLINE_ID = "tagline"
private const val TOOLBAR_ID = "toolbar"
private const val MODAL_ID = "modal"

/**
 * The start screen stands where the bowl will be, which is hidden until START, stacked with room between
 * each: the 42 cm panel; 6 cm over its crest the 4 cm tagline; and 7 cm
 * over that the 34 cm tall title, its top at about 1.8 m.
 */
private val START_PANEL_POSITION get() = Vector3(BOWL_BASE.x, BOWL_BASE.y + 0.3f, BOWL_BASE.z)
private val TAGLINE_POSITION get() = Vector3(BOWL_BASE.x, BOWL_BASE.y + 0.62f, BOWL_BASE.z)
private val TITLE_POSITION get() = Vector3(BOWL_BASE.x, BOWL_BASE.y + 0.88f, BOWL_BASE.z)

/** Half as wide again as the panel under it. */
private const val TITLE_WIDTH = 0.56f

/** The panel comes in growing from this share of its size. */
private const val PANEL_POP_FROM = 0.9f

/** How long the sky takes to paint itself all round when it is turned on, and to wipe itself away when turned off. */
private const val SKY_REVEAL_MILLIS = 2400
private const val SKY_WIPE_MILLIS = 1200
/** Small enough not to be seen at the title while its shader compiles. */
private const val GLOSS_WARM_UP_SIZE = 0.0005f

/** Straight ahead, in the head's own space. */
private val LOOK_AHEAD = Vector3(0f, 0f, -1f)

/** How long every tier's stone is drawn unseen at the start, for its shader to be compiled. */
private const val GEM_WARM_UP_MILLIS = 2000L

/** How long the sky is drawn unseen at the start, for its shader to be compiled before it is ever shown. */
private const val SKY_WARM_UP_MILLIS = 1500L

/** How long the panel and the title take to fade in or out, and the bowl to fade in. */
private const val FADE_MILLIS = 400

private const val FADE_FRAME_MILLIS = 16L

/** A floating score starts this far above where it happened, so the gem doesn't hide it. */
private const val POINTS_LIFT = 0.06f

/** How far above a new gem its card floats, to its centre, and the lowest it goes over the rim. */
private const val NEW_GEM_CARD_LIFT = 0.14f
private const val NEW_GEM_CARD_ABOVE_RIM = 0.1f

/** The lowest a floating score starts above the rim, so it isn't lost among the gems. */
private const val POINTS_ABOVE_RIM = 0.05f

/** The kit's "rise + fade ~0.8 s": how long a floating score shows, and how far it rises meanwhile. */
private const val POINTS_MILLIS = 800L
private const val POINTS_RISE = 0.06f

/**
 * The UI's column beside the game: 55 cm to the bowl's right, as seen from
 * where the player stood when the Stage opened, clear of its 25 cm rim and of the throw's arc.
 */
private val SIDE_X get() = BOWL_BASE.x + 0.55f

/**
 * In play, top to bottom with room between each: the title, drawn at three quarters of its start-screen size
 * (42 cm across); the 4 cm tagline; the 9 cm score; and the button, its foot level with the rim.
 */
private const val SIDE_TITLE_SCALE = 0.75f
private val PLAY_TITLE_POSITION get() = Vector3(SIDE_X, BOWL_BASE.y + 0.605f, BOWL_BASE.z)
private val PLAY_TAGLINE_POSITION get() = Vector3(SIDE_X, BOWL_BASE.y + 0.405f, BOWL_BASE.z)
private val HUD_POSITION get() = Vector3(SIDE_X, BOWL_BASE.y + 0.29f, BOWL_BASE.z)
private val MENU_POSITION get() = Vector3(SIDE_X, BOWL_BASE.y + 0.18f, BOWL_BASE.z)

/** BACK TO MENU at about six tenths of the kit's button, to go with the half-size score panel. */
private const val MENU_BUTTON_SCALE = 0.6f

/**
 * At game over, stacked as on the start screen: the 38 cm game-over panel, its foot at the rim; over its crest
 * the tagline; over that the title.
 */
private val GAME_OVER_POSITION get() = Vector3(SIDE_X, BOWL_BASE.y + 0.4f, BOWL_BASE.z)
private val GAME_OVER_TAGLINE_POSITION get() = Vector3(SIDE_X, BOWL_BASE.y + 0.695f, BOWL_BASE.z)
private val GAME_OVER_TITLE_POSITION get() = Vector3(SIDE_X, BOWL_BASE.y + 0.895f, BOWL_BASE.z)

/**
 * The settings and exit buttons, always under the panel showing: under START on the start screen, under BACK TO
 * MENU in play, and under REPLAY at game over, their 7 cm mounts clear of each button's foot: big enough to hit
 * at arm's length.
 */
private const val TOOLBAR_SCALE = 0.9f
private val START_TOOLBAR_POSITION get() = Vector3(BOWL_BASE.x, BOWL_BASE.y - 0.02f, BOWL_BASE.z)
private val PLAY_TOOLBAR_POSITION get() = Vector3(SIDE_X, BOWL_BASE.y + 0.11f, BOWL_BASE.z)
private val GAME_OVER_TOOLBAR_POSITION get() = Vector3(SIDE_X, BOWL_BASE.y + 0.115f, BOWL_BASE.z)

/**
 * The settings panel and the exit question open where the screen's main panel is, a little nearer the player,
 * smaller and higher, so they stand in front of the title and clear of the settings and exit buttons under them;
 * the panels they cover are hidden while they are open.
 */
private const val MODAL_SCALE = 0.85f
private const val MODAL_FORWARD = 0.08f
private const val MODAL_LIFT = 0.05f
private val START_MODAL_POSITION =
    Vector3(START_PANEL_POSITION.x, START_PANEL_POSITION.y + MODAL_LIFT, START_PANEL_POSITION.z + MODAL_FORWARD)
// In play it stands higher still, so its button clears BACK TO MENU, which stays showing under it.
private val PLAY_MODAL_POSITION get() = Vector3(SIDE_X, BOWL_BASE.y + 0.46f + MODAL_LIFT, BOWL_BASE.z + MODAL_FORWARD)
private val GAME_OVER_MODAL_POSITION =
    Vector3(GAME_OVER_POSITION.x, GAME_OVER_POSITION.y + MODAL_LIFT, GAME_OVER_POSITION.z + MODAL_FORWARD)

/** The share of the way to its place the title and tagline cover each frame: settled in about half a second. */
private const val LAYOUT_GLIDE = 0.1f

/**
 * Where the 35 × 14 cm hint card floats from the gem on the platform: centred under it, its top clear of the
 * flower, and a little nearer the player so the flower doesn't hide it.
 */
private const val HINT_BELOW_GEM = 0.14f
private const val HINT_TOWARD_PLAYER = 0.12f

/** The feedback cards' place: between the rim and the HUD, over the middle of the bowl. */
private val NOTICE_POSITION get() = Vector3(BOWL_BASE.x, BOWL_BASE.y + 0.34f, BOWL_BASE.z)

/**
 * Glints on the gems: one every 0.25 to 0.6 s, a third of them on the gem waiting on the flower, the rest on one
 * in the bowl picked at random.
 */
private const val GLINT_MIN_MILLIS = 250L
private const val GLINT_EXTRA_MILLIS = 350L
private const val GLINT_ON_WAITING = 0.35f
private const val GLINT_SEED = 7

/** How far below the bowl's base a gem has to be before it counts as out. */
private const val OUT_OF_BOWL_MARGIN = 0.02f

private const val WATCH_INTERVAL_MS = 100L

/**
 * How hard a gem has to hit the bowl or another gem to be heard, and how hard for the sound at full: changes of speed
 * in meters a second. A gem resting against another, pushed by the pile, stays silent.
 */
private const val CLINK_MIN_SPEED = 0.08f
private const val CLINK_FULL_SPEED = 1.6f

/** The least time between two hit sounds from one gem, so one bouncing in place doesn't buzz. */
private const val CLINK_GAP_MILLIS = 90L

/** A gem this wide rings at the recorded pitch; wider ones lower, narrower ones higher, by this power. */
private const val CLINK_REFERENCE_SIZE = 0.1f
private const val CLINK_PITCH_BY_SIZE = 0.6f

/**
 * Rolling: what gems in the bowl move in one [WATCH_INTERVAL_MS] check. A gem moving more than [ROLLING_LIMIT] is
 * falling, not rolling; together they roll at full sound when they cover [FULL_ROLL].
 */
private const val ROLLING_LIMIT = 0.05f
private const val FULL_ROLL = 0.03f

/** The sound a feedback card comes with, if any: merges and departures make their own when they happen. */
private fun soundFor(notice: Notices.Notice): Sfx.Sound? =
    when (notice) {
        is Notices.Notice.Combo, Notices.Notice.Sparkling, Notices.Notice.Brilliant -> Sfx.Sound.COMBO
        // The first gem of every run is no discovery.
        is Notices.Notice.NewGem -> if (notice.tier == GemTier.ROSE_QUARTZ) null else Sfx.Sound.DISCOVERED
        Notices.Notice.NewRecord -> Sfx.Sound.DISCOVERED
        Notices.Notice.Merge, Notices.Notice.OutOfBowl -> null
    }

/** How often reported touches are turned into fusions, and the feedback line moved along: about once a frame. */
private const val TOUCH_POLL_MS = 16L

/** How often the player's position is read; fast enough that the platform glides rather than steps. */
private const val HEAD_POLL_MS = 50L

