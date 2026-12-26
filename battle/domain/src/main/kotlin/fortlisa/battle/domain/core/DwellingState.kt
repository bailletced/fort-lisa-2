package fortlisa.battle.domain.core

import fortlisa.battle.domain.def.DwellingDef
import fortlisa.battle.domain.def.PlaceDef

/** Where the escort of the light is at (engine.md §12). */
class DwellingState(val def: DwellingDef) {
    /** Who carries the light; null while it lies on the ground, and once it is set. */
    var bearer: Hero? = null

    /** In the hearth, for good. */
    var isLightSet: Boolean = false

    /** From then on, it fades on the ground. */
    var hasLightMoved: Boolean = false

    /** Of the whole team. */
    var shards: Int = 0

    /** Where the hidden ones not found yet lie. */
    val shardsLeft: MutableList<PlaceDef> = def.hiddenShards.toMutableList()

    /** Ids, in the order they were raised. */
    val raisedRuins: MutableList<String> = ArrayList()

    /** The attackers up to this id were there from the start: they do not count as a wave. */
    var lastLurkerId: Int = 0
}
