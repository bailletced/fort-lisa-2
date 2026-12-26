package fortlisa.apps.server.dwelling

import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.Terrain
import net.kyori.adventure.text.Component
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.Entity
import net.minestom.server.entity.EntityType
import net.minestom.server.entity.Player
import net.minestom.server.entity.metadata.display.AbstractDisplayMeta
import net.minestom.server.entity.metadata.display.AbstractDisplayMeta.BillboardConstraints
import net.minestom.server.entity.metadata.display.ItemDisplayMeta
import net.minestom.server.entity.metadata.display.TextDisplayMeta
import net.minestom.server.instance.Instance
import net.minestom.server.item.ItemStack
import net.minestom.server.item.Material
import kotlin.math.floor

/** Something to find or to use in a dwelling: an object that shines in the dark, and the text over it, if any. */
internal class Sight private constructor(private val entities: List<Entity>) {
    fun remove() = entities.forEach(Entity::remove)

    companion object {
        /** Blocks over the feet. */
        private const val OBJECT_HEIGHT = 0.6
        private const val TEXT_HEIGHT = 1.5
        private const val BEACON_HEIGHT = 3.0
        private const val BEACON_SCALE = 4.0
        private const val FULL_LIGHT = 15
        private const val TEXT_WIDTH = 160
        private const val BOX = 2f

        fun thing(instance: Instance, at: Pos, material: Material, text: Component?): Sight {
            val thing = Entity(EntityType.ITEM_DISPLAY)
            thing.editEntityMeta(ItemDisplayMeta::class.java) { meta ->
                meta.setItemStack(ItemStack.of(material))
                // A flat item would be a line, seen from its side.
                meta.billboardRenderConstraints = BillboardConstraints.VERTICAL
                meta.shine()
                meta.scale = Vec(1.0)
            }
            thing.showAt(instance, at.add(0.0, OBJECT_HEIGHT, 0.0))
            return Sight(listOfNotNull(thing, text?.let { words(instance, at, it) }))
        }

        /** A [thing] whose name is read from afar, even through the walls. */
        fun beacon(instance: Instance, at: Pos, material: Material, text: Component): Sight {
            val name = words(instance, at.add(0.0, BEACON_HEIGHT, 0.0), text)
            name.editEntityMeta(TextDisplayMeta::class.java) { meta ->
                meta.isSeeThrough = true
                meta.scale = Vec(BEACON_SCALE)
            }
            return Sight(thing(instance, at, material, text = null).entities + name)
        }

        /** Written for [player] alone. */
        fun wordsFor(player: Player, instance: Instance, at: Pos, text: Component): Sight {
            val words = words(instance, at, text)
            words.isAutoViewable = false
            words.addViewer(player)
            return Sight(listOf(words))
        }

        private fun words(instance: Instance, at: Pos, text: Component): Entity {
            val words = Entity(EntityType.TEXT_DISPLAY)
            words.editEntityMeta(TextDisplayMeta::class.java) { meta ->
                meta.setText(text)
                meta.lineWidth = TEXT_WIDTH
                meta.billboardRenderConstraints = BillboardConstraints.CENTER
                meta.shine()
            }
            words.showAt(instance, at.add(0.0, TEXT_HEIGHT, 0.0))
            return words
        }

        private fun AbstractDisplayMeta.shine() {
            setBrightness(FULL_LIGHT, FULL_LIGHT)
            width = BOX
            height = BOX
        }

        private fun Entity.showAt(instance: Instance, at: Pos) {
            setNoGravity(true)
            setHasPhysics(false)
            setInstance(instance, at)
        }
    }
}

/** Where one stands at [place]: on the floor, or on the wall there. */
internal fun ArenaDef.standingAt(place: PlaceDef): Pos {
    val (x, z) = floor(place.x).toInt() to floor(place.z).toInt()
    val height = if (terrainAt(x, z) == Terrain.WALL) wallHeightAt(x, z) else 0
    return Pos(place.x, floorY + 1.0 + height, place.z)
}
