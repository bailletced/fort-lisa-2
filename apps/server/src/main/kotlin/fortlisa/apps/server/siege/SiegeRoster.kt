package fortlisa.apps.server.siege

import fortlisa.apps.server.runner.SessionPlan
import fortlisa.battle.domain.api.DwellingView
import fortlisa.battle.domain.api.HeroView
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.MoveHero
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.SiegeDef
import fortlisa.battle.domain.def.UnitDef
import net.minestom.server.entity.Player

/** Who plays the current siege. Owned by the tick task: [SiegeControls] reads the players, [SiegeStage] shows them. */
class SiegeRoster {
    /** Null when the session is no siege, or replays one: the players then only watch. */
    var siege: LiveSiege? = null

    /** As of the last tick, played or replayed; null when the scenario has no dwelling (engine.md §12). */
    internal var dwelling: DwellingView? = null

    /** The unit type of the light; null when the scenario has no dwelling. */
    internal var lightType: String? = null

    /** By player, in the order they arrived. */
    val heroPlayers: MutableMap<Player, HeroPlayer> = LinkedHashMap()
    private var lastPlayerId = 0

    /** Id 0 is that of `/battle start`. */
    fun admit(player: Player) {
        heroPlayers[player] = HeroPlayer(player, playerId = ++lastPlayerId)
    }

    /** The unit is shown by a player's own body. */
    fun isPlayed(unit: UnitView): Boolean = unit.team == SiegeDef.DEFENDERS && unit.type == siege?.def?.hero?.unit
}

/** The siege being played, never a replay. */
class LiveSiege(val plan: SessionPlan, val def: SiegeDef) {
    val arena: ArenaDef = plan.resolvedScenario.definition.arena
    val heroDef: UnitDef = plan.resolvedScenario.definition.unitTypes.first { it.id == def.hero.unit }

    /** As of the last tick. */
    var phase: MatchPhase = MatchPhase.DEPLOY
}

/** A player, and what the server remembers of their hero from one tick to the next. */
class HeroPlayer(val player: Player, val playerId: Int) {
    var hasJoined: Boolean = false

    /** As last published; null until the session publishes it. */
    var hero: HeroView? = null

    /** The last one sent: the next is sent only if it differs. */
    var lastMove: MoveHero? = null

    /** What they were last given to hold; null before. */
    internal var held: HeroHands.Held? = null

    /** As the player sees it; kept from one session to the next, as their client does. */
    internal var cooldown = ShockwaveCooldown.Cooldown(weapon = "", ticks = 0)

    /** How long the player has been away from their hero. */
    var ticksApart: Int = 0

    /** For a new session. */
    fun forget() {
        hasJoined = false
        hero = null
        lastMove = null
        ticksApart = 0
        held = null
    }
}
