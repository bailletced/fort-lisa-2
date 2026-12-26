package fortlisa.apps.server.siege

import fortlisa.apps.server.chat.ChatLines
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.minestom.server.component.DataComponents
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.GameMode
import net.minestom.server.entity.Player
import net.minestom.server.item.ItemStack
import net.minestom.server.item.Material
import net.minestom.server.tag.Tag

/** What a player holds and may do in a siege: on foot, with a sword, three orders and the bell that starts it. */
internal object HeroOutfit {
    const val SWORD_SLOT = 0
    const val RALLY_SLOT = 1
    const val STAND_SLOT = 2
    const val ASSAULT_SLOT = 3
    const val BELL_SLOT = 8

    val SWORD: ItemStack = item(Material.IRON_SWORD, "Left click: strike. Right click: shockwave")

    /** Without what Minecraft does with a spear: the engine alone decides what a click does. */
    val LANCE: ItemStack = item(Material.IRON_SPEAR, "Left click: thrust. Right click: shockwave")
        .without(DataComponents.PIERCING_WEAPON)
        .without(DataComponents.KINETIC_WEAPON)

    private val ITEMS = mapOf(
        SWORD_SLOT to SWORD,
        RALLY_SLOT to item(Material.BLUE_BANNER, "Key 2: rally to me"),
        STAND_SLOT to item(Material.SHIELD, "Key 3: stand where I am"),
        ASSAULT_SLOT to item(Material.GOLDEN_AXE, "Key 4: assault their camp"),
        BELL_SLOT to item(Material.BELL, "Right click: start, or play again"),
    )

    /** Set while the player is in a siege; read by the listeners, on any thread. */
    private val IN_A_SIEGE: Tag<Boolean> = Tag.Boolean("in_a_siege").defaultValue(false)

    fun isWornBy(player: Player): Boolean = player.getTag(IN_A_SIEGE)

    /** Equips the player and puts them where the heroes appear. The help is sent only on entering the siege. */
    fun putOn(player: Player, siege: LiveSiege) {
        if (!isWornBy(player)) helpOf(siege).forEach(player::sendMessage)
        player.setTag(IN_A_SIEGE, true)
        for ((slot, item) in ITEMS) player.inventory.setItemStack(slot, item)
        player.itemInOffHand = ItemStack.AIR
        player.setHeldItemSlot(SWORD_SLOT.toByte())
        player.gameMode = GameMode.ADVENTURE
        player.health = MAX_HEALTH
        val at = siege.def.hero.at
        player.teleport(Pos(at.x, siege.arena.floorY + 1.0, at.z, TOWARDS_THE_ENEMY, 0f))
    }

    /** Back to a free camera, as outside a siege. */
    fun takeOff(player: Player) {
        if (!isWornBy(player)) return
        player.setTag(IN_A_SIEGE, false)
        player.inventory.clear()
        player.health = MAX_HEALTH
        player.gameMode = GameMode.CREATIVE
        player.isFlying = true
    }

    private fun helpOf(siege: LiveSiege): List<String> =
        if (siege.def.dwelling == null) ChatLines.SIEGE_HELP else ChatLines.DWELLING_HELP

    private fun item(material: Material, name: String): ItemStack =
        ItemStack.of(material).withCustomName(Component.text(name).decoration(TextDecoration.ITALIC, false))

    const val MAX_HEALTH = 20f

    /** The attackers come from −X (engine.md §1). */
    private const val TOWARDS_THE_ENEMY = 90f
}

internal val Player.isInASiege: Boolean get() = HeroOutfit.isWornBy(this)

internal val Player.holdsTheBell: Boolean get() = heldSlot.toInt() == HeroOutfit.BELL_SLOT
