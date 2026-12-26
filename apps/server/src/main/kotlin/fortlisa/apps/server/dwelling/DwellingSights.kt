package fortlisa.apps.server.dwelling

import fortlisa.apps.server.siege.DwellingWords
import fortlisa.battle.domain.api.DwellingView
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.DwellingDef
import fortlisa.battle.domain.def.Place
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.SiegeDef
import net.kyori.adventure.text.Component
import net.minestom.server.instance.Instance
import net.minestom.server.item.Material

/** What hands may use in a dwelling (engine.md §12), shown where it is until it is used. */
internal class DwellingSights(private val instance: Instance, private val arena: ArenaDef, def: DwellingDef) {
    private val ruins = def.ruins.associateTo(mutableMapOf()) { ruin ->
        ruin.id to show(ruin.at, Material.CRACKED_STONE_BRICKS, DwellingWords.ruin(ruin))
    }
    private val shards = def.hiddenShards.associateWithTo(mutableMapOf()) { show(it, Material.AMETHYST_SHARD, null) }
    private val lasting =
        def.weapons.map { show(it.at, Material.IRON_SPEAR, DwellingWords.weapon(it)) } +
            def.altars.map { show(it, Material.LODESTONE, null) }
    private var hearth: Sight? = Place.find(arena, def.hearth, SiegeDef.DEFENDERS)
        ?.let { Sight.seenFromAfar(instance, arena.standingAt(it), Material.CAMPFIRE, DwellingWords.HEARTH) }

    fun update(view: DwellingView) {
        view.raisedRuins.forEach { ruins.remove(it)?.remove() }
        shards.keys.filter { it !in view.shardsLeft }.forEach { shards.remove(it)?.remove() }
        if (view.isLightSet) {
            hearth?.remove()
            hearth = null
        }
    }

    fun remove() {
        ruins.values.forEach(Sight::remove)
        shards.values.forEach(Sight::remove)
        lasting.forEach(Sight::remove)
        hearth?.remove()
    }

    private fun show(place: PlaceDef, material: Material, text: Component?): Sight =
        Sight.thing(instance, arena.standingAt(place), material, text)
}
