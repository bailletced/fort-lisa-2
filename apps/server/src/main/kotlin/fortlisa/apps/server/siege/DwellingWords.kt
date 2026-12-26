package fortlisa.apps.server.siege

import fortlisa.battle.domain.api.AtHand
import fortlisa.battle.domain.api.DwellingView
import fortlisa.battle.domain.api.Gift
import fortlisa.battle.domain.api.HandAction
import fortlisa.battle.domain.api.HeroView
import fortlisa.battle.domain.def.RuinDef
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.WeaponDef
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor

/** Everything a dwelling tells its players. */
internal object DwellingWords {
    val HEARTH: Component = Component.text("The hearth", NamedTextColor.GOLD)
    val NEXT_DOOR: Component = Component.text("The next door", NamedTextColor.GOLD)

    fun weapon(weaponDef: WeaponDef): Component = Component.text(nameOf(weaponDef.ability), NamedTextColor.AQUA)

    fun ruin(ruin: RuinDef): Component {
        val terrains = ruin.terrain.map { it.terrain }
        val effects = listOfNotNull(
            "closes a way in".takeIf { Terrain.WALL in terrains && ruin.garrison.isEmpty() },
            "opens a way up".takeIf { Terrain.LADDER in terrains },
        ) + ruin.garrison.groupBy({ it.unit }, { it.count }).map { (unit, counts) -> "calls ${counts.sum()} ${unit}s" }
        return title("Ruin: ${nameOf(ruin.id)}", NamedTextColor.LIGHT_PURPLE, "${effects.joinToString()} (1 shard)")
    }

    fun gift(gift: Gift): Component {
        val effect = when (gift) {
            Gift.COURAGE -> "Blows hurt you less, and yours throw twice as far"
            Gift.JUSTICE -> "Who you strike is marked: your guards turn on it, and every blow hurts it more"
            Gift.PATIENCE -> "Who you strike is slowed, and the light grows back"
        }
        return title(nameOf(gift.name), NamedTextColor.GOLD, effect)
    }

    /** What F would do now; null when there is nothing worth a line. */
    fun prompt(atHand: AtHand, view: DwellingView): Component? {
        val subject = nameOf(atHand.subject.orEmpty())
        val text = when (atHand.action) {
            HandAction.CHOOSE_GIFT -> "[F] Receive $subject"
            HandAction.SET_LIGHT -> "[F] Set the light"
            HandAction.TAKE_LIGHT -> "[F] Take the light"
            HandAction.TAKE_SHARD -> "[F] Take the shard"
            HandAction.TAKE_WEAPON -> "[F] Take: $subject"
            HandAction.RAISE_RUIN -> ruinPrompt(subject, atHand.isReady, view)
            HandAction.DROP_LIGHT -> null
        }
        return text?.let { Component.text(it, if (atHand.isReady) NamedTextColor.GREEN else NamedTextColor.RED) }
    }

    private fun ruinPrompt(ruin: String, isReady: Boolean, view: DwellingView): String = when {
        isReady -> "[F] Raise: $ruin (1 of your ${view.shards} shards)"
        view.shards == 0 && !view.isLightSet -> "$ruin: the light, once set, gives shards"
        view.shards == 0 -> "$ruin: you have no shard left"
        else -> "$ruin: somebody stands in the way"
    }

    /**
     * What is left to do, before the assaults and between them; null while one is on. Short: Minecraft cuts a line
     * wider than the screen, and this one shares it with others.
     */
    fun objective(hero: HeroView, view: DwellingView, isCompanionWaiting: Boolean): String? = when {
        view.isLightSet -> "Receive a gift on an altar".takeIf { hero.offer.isNotEmpty() }
        view.bearerId == null -> "Take the light"
        hero.carriesLight(view) -> "To the hearth! [F] drops the light"
        isCompanionWaiting -> "The light waits: key 2 calls it"
        else -> "Lead the light to the hearth"
    }

    private fun title(name: String, color: NamedTextColor, effect: String): Component =
        Component.text(name, color).appendNewline().append(Component.text(effect, NamedTextColor.WHITE))

    /** Those received, for the line of the hero; null before the first. */
    fun gifts(hero: HeroView): String? = hero.gifts.takeIf { it.isNotEmpty() }?.joinToString { nameOf(it.name) }

    private fun nameOf(id: String): String = id.replace('_', ' ').lowercase().replaceFirstChar(Char::uppercase)
}
