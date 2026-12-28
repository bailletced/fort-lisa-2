package fortlisa.apps.server.siege

import fortlisa.apps.server.render.wsee.WseeModelPack
import net.minestom.server.component.DataComponents
import net.minestom.server.entity.EquipmentSlotGroup
import net.minestom.server.entity.attribute.Attribute
import net.minestom.server.entity.attribute.AttributeModifier
import net.minestom.server.entity.attribute.AttributeOperation
import net.minestom.server.item.ItemStack
import net.minestom.server.item.Material
import net.minestom.server.item.component.AttributeList
import net.minestom.server.item.component.SwingAnimation

/**
 * A gesture of the hand, played by changing the item in it at every tick. The blow is seen to land on [strikeTick],
 * counted from the first frame, 0: the windupTicks of the abilities that play it (data/units/wayfarer.yaml).
 */
enum class HeldClip(val ticks: Int, val strikeTick: Int) {
    IDLE(ticks = 1, strikeTick = 0),

    /** From the right to the left. */
    SLASH_RIGHT(ticks = 10, strikeTick = 3),

    /** From the left to the right: it follows [SLASH_RIGHT]. */
    SLASH_LEFT(ticks = 10, strikeTick = 3),
    THRUST(ticks = 10, strikeTick = 4),

    /** Raised high, then down on the ground. */
    SMASH(ticks = 16, strikeTick = 8),

    /** Raised before the face, then thrown forward: what it sends leaves on the strike. */
    CAST(ticks = 14, strikeTick = 6),
    ;

    val id = name.lowercase()
}

enum class WeaponShape(val clips: Set<HeldClip>) {
    SWORD(setOf(HeldClip.IDLE, HeldClip.SLASH_RIGHT, HeldClip.SLASH_LEFT, HeldClip.SMASH, HeldClip.CAST)),
    LANCE(setOf(HeldClip.IDLE, HeldClip.THRUST, HeldClip.SMASH, HeldClip.CAST)),
    ;

    val id = name.lowercase()
}

/** What a gift makes of the blade; [BARE] without any. */
enum class BladeLook {
    BARE,
    COURAGE,
    JUSTICE,
    PATIENCE,
    ;

    val id = name.lowercase()
}

/** A weapon as a player sees it in their own hand: an item with one model per tick of each clip ([HeldWeaponPack]). */
data class HeldWeapon(val shape: WeaponShape, val look: BladeLook) {
    val idle: ItemStack get() = BASE.with(DataComponents.ITEM_MODEL, frameModel(HeldClip.IDLE, 0))

    /** What to hold [tick] ticks after the start of [clip]: its frames, one per tick, then [idle]. */
    fun at(clip: HeldClip, tick: Int): ItemStack {
        require(clip in shape.clips) { "a ${shape.id} has no clip ${clip.id}: ${shape.clips.map { it.id }}" }
        require(tick >= 0) { "a clip starts at tick 0, not $tick" }
        return if (tick < clip.ticks) BASE.with(DataComponents.ITEM_MODEL, frameModel(clip, tick)) else idle
    }

    private fun frameModel(clip: HeldClip, tick: Int): String =
        "${WseeModelPack.NAMESPACE}:${HeldWeaponPack.framePath(this, clip, tick)}"

    private companion object {
        /** At 20 blows per second, a blow needs no time to gather strength again. */
        const val ATTACK_SPEED = 20.0
        val NO_SWING = SwingAnimation(SwingAnimation.Type.NONE, 1)

        /**
         * The client moves a held item by itself in three ways, which would add to the clips: the swing of the arm, off
         * here; the dip of a weapon that gathers strength after a blow, gone at this attack speed; and the change of
         * item, off in the item definition of each frame. The same material for all: another one would be a new weapon.
         */
        val BASE: ItemStack = ItemStack.of(Material.IRON_SWORD)
            .with(DataComponents.ATTACK_ANIMATION, NO_SWING)
            .with(DataComponents.INTERACT_ANIMATION, NO_SWING)
            .with(
                DataComponents.ATTRIBUTE_MODIFIERS,
                AttributeList(
                    AttributeList.Modifier(
                        Attribute.ATTACK_SPEED,
                        AttributeModifier("fortlisa:held_weapon", ATTACK_SPEED, AttributeOperation.ADD_VALUE),
                        EquipmentSlotGroup.MAIN_HAND,
                    ),
                ),
            )
    }
}
