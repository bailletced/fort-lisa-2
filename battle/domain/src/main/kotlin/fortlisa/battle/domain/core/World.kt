package fortlisa.battle.domain.core

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.MatchResult
import fortlisa.battle.domain.api.StateChanged
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.def.ChargeParams
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.nav.NavGrid
import fortlisa.battle.domain.random.Rng

/** The whole simulation state that systems read and write (contracts.md C1b). */
class World(
    val definition: MatchDefinition,
    /** Sorted by id. */
    val units: MutableList<UnitState>,
    /** Sorted by id. */
    val projectiles: MutableList<Projectile>,
    val nav: NavGrid,
    var spatial: SpatialQuery,
    val rng: Rng,
    /** Cleared in phase 0. */
    val events: MutableList<BattleEvent>,
    /** Non-null iff debug. */
    val debug: DebugCollector?,
    var tick: Int,
    var phase: MatchPhase,
    var battleStartTick: Int?,
    /** Set by EndSystem (engine.md §9). */
    var result: MatchResult?,
) {
    private var lastProjectileId = 0

    /** Binary search: units stay sorted by id. */
    fun unit(id: Int): UnitState? {
        var lo = 0
        var hi = units.size - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val midId = units[mid].id
            when {
                midId < id -> lo = mid + 1
                midId > id -> hi = mid - 1
                else -> return units[mid]
            }
        }
        return null
    }

    /** Projectiles have their own sequence, starting at 1 (engine.md §4). */
    fun nextProjectileId(): Int = ++lastProjectileId

    /**
     * The only way to change state: the one [trigger] leads to (engine.md §5.5), stateTicks = 0, animation (§5.6),
     * StateChanged. An illegal trigger is an IllegalStateException.
     */
    fun fire(u: UnitState, trigger: UnitTrigger) {
        val from = u.state
        val to = checkNotNull(from.on(trigger)) { "unit ${u.id}: $trigger is illegal in $from" }
        u.state = to
        u.stateTicks = 0
        val clip = when (to) {
            UnitStateKind.IDLE, UnitStateKind.KNOCKED_BACK -> u.def.animations.idle

            UnitStateKind.APPROACH -> u.def.animations.move

            UnitStateKind.WINDUP -> {
                val ability = checkNotNull(u.pendingAbility) { "WINDUP without pendingAbility" }
                u.def.abilities[ability].animation
            }

            UnitStateKind.DEAD -> u.def.animations.death

            UnitStateKind.FLEEING -> u.def.animations.flee

            UnitStateKind.CHARGING -> checkNotNull(chargeParams(u)) { "CHARGING without a charge ability" }.runAnimation

            UnitStateKind.RECOVER -> chargeParams(u)?.stopAnimation // otherwise the attack clip keeps playing
        }
        if (clip != null) {
            u.animation = clip
            u.animationStartTick = tick
        }
        events += StateChanged(u.id, from, to)
    }

    private fun chargeParams(u: UnitState): ChargeParams? =
        u.pendingAbility?.let { u.def.abilities[it].params as? ChargeParams }
}
