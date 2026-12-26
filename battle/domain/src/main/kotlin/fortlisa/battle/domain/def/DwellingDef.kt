package fortlisa.battle.domain.def

/** The room where a siege starts by an escort: its banner is a light to set in the hearth (engine.md §12, ADR 0032). */
data class DwellingDef(
    /** A place of the arena. */
    val hearth: String,
    /** Carries the light for a player who is alone. */
    val companion: HeroDef,
    /** Given to the team when the light is set. */
    val shards: Int,
    /** Where others lie. */
    val hiddenShards: List<PlaceDef>,
    /** Arrives when the light is set. */
    val garrison: List<ArmyEntry>,
    /** Attackers there from the start, anywhere in the arena: they do not count as a wave. */
    val lurkers: List<ArmyEntry>,
    val ruins: List<RuinDef>,
    val weapons: List<WeaponDef>,
    /** Where the gifts of an offer appear, one each. */
    val altars: List<PlaceDef>,
) {
    /** Every defender that may arrive during the battle, besides the heroes. */
    val reinforcements: List<ArmyEntry>
        get() = buildList {
            add(companion.entry)
            addAll(garrison)
            for (ruin in ruins) addAll(ruin.garrison)
        }

    companion object {
        /** The place of the arena where the next door opens, once the room is held. */
        const val DOOR = "door"

        const val ALTARS = 2

        /** Every set of them is checked at load time (RuinsKeepTheWaysOpenRule). */
        const val MAX_RUINS = 6
    }
}

/** Raised for a shard. */
data class RuinDef(
    val id: String,
    /** Where a hero stands to raise it. */
    val at: PlaceDef,
    /** Added to those of the arena. */
    val terrain: List<TerrainZone>,
    val garrison: List<ArmyEntry>,
)

/** It turns the basic blow of the hero who holds it into [ability], one of its other abilities. */
data class WeaponDef(val ability: String, val at: PlaceDef)
