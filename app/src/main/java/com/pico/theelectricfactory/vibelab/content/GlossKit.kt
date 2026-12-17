package com.pico.theelectricfactory.vibelab.content

import android.graphics.Color as AndroidColor
import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.AssetBundle
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.math.Color3
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI

/**
 * The aiming kit's look: polished candy glass in the colour of the gem being thrown, drawn by the `GlossyBead` shader
 * graph (Spatial Editor, `editor-asset`, material [MATERIAL_PATH]). The arc's beads, the elastic, its handle, the
 * landing ring and the flower's ring are all real 3D shapes sharing the one material, so [tint] recolours the whole
 * kit at once and [lookAt] slides every highlight as the head turns.
 *
 * The shapes are built at unit size and scaled where they are used; [release] frees them with the Stage.
 */
internal class GlossKit private constructor(private val material: ShaderGraphMaterial) {
    private val sphere = MeshResource.createSphere(1f).apply { toGlobal() }
    private val tube = MeshResource.createCylinder(1f, 1f).apply { toGlobal() }
    private val torus = MeshResource.createTorus(RING_OUTER, RING_INNER).apply { toGlobal() }

    /** A bead [diameter] across: the arc's marks and the elastic's handle. */
    fun bead(diameter: Float): Entity =
        ModelEntity(sphere, material).apply {
            setName("GlossBead")
            components[TransformComponent::class.java]?.setScaleVector(Vector3(diameter / 2))
        }

    /**
     * A thread [thickness] across and one meter long on its own Z axis, so scaling Z sets its length, as the elastic
     * expects. The cylinder stands on Y, so it is laid along Z inside its holder.
     */
    fun thread(thickness: Float): Entity {
        val cylinder =
            ModelEntity(tube, material).apply {
                components[TransformComponent::class.java]?.apply {
                    setScaleVector(Vector3(thickness / 2, 1f, thickness / 2))
                    setQuaternion(Quat(Vector3(1f, 0f, 0f), PI.toFloat() / 2))
                }
            }
        return Entity().apply {
            setName("GlossThread")
            addChild(cylinder)
        }
    }

    /** A ring [diameter] across, lying flat, face up: the landing marker. */
    fun ring(diameter: Float): Entity =
        ModelEntity(torus, material).apply {
            setName("GlossRing")
            components[TransformComponent::class.java]?.setScaleVector(Vector3(diameter / (2 * RING_OUTER)))
        }

    /** Puts the kit's material on every part of [entity] (the flower's ring, made in the Editor). */
    fun dress(entity: Entity) {
        entity.components[ModelComponent::class.java]?.let { model ->
            for (i in 0 until model.materials.size) model.materials[i] = material
        }
        entity.getChildren().forEach { dress(it) }
    }

    /** Recolours the whole kit: [color] is packed ARGB, the gem's light colour. */
    fun tint(color: Int) {
        material.setParameter(
            TINT,
            Color3(AndroidColor.red(color) / 255f, AndroidColor.green(color) / 255f, AndroidColor.blue(color) / 255f),
        )
    }

    /** Where the head looks, a unit direction in the Stage's space; the highlights follow it. */
    fun lookAt(forward: Vector3) {
        material.setParameter(HEAD_FORWARD, forward)
    }

    fun release() {
        sphere.close()
        tube.close()
        torus.close()
    }

    companion object {
        private const val BUNDLE = "asset://editor-asset.bundle"
        private const val MATERIAL_PATH = "Scenes/GlossyBead/Root/Cube/DefaultMaterial"
        private const val TINT = "Tint"
        private const val HEAD_FORWARD = "HeadForward"

        /** The torus's own proportions: a slim tube round a wide hole. */
        private const val RING_OUTER = 1f
        private const val RING_INNER = 0.86f

        /** Loads the kit's material, or null if the graph can't be loaded (the kit then keeps its flat sprites). */
        suspend fun load(): GlossKit? =
            try {
                val bundle = withContext(Dispatchers.IO) { AssetBundle.load(BUNDLE) }
                val material = ShaderGraphMaterial.loadFromAssetBundle(bundle, MATERIAL_PATH).apply { toGlobal() }
                bundle.close()
                GlossKit(material)
            } catch (e: Exception) {
                Log.w("GlossKit", "GlossyBead shader unavailable; the aiming kit keeps its flat look", e)
                null
            }
    }
}
