package fortlisa.battle.domain.core

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.MatchResult
import fortlisa.battle.domain.api.StateChanged
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.ChargeParams
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.TerrainZone
import fortlisa.battle.domain.nav.Navigation
import fortlisa.battle.domain.random.Rng

/** The whole simulation state that systems read and write (contracts.md C1b). */
class World(
    val definition: MatchDefinition,
    /** Sorted by id. */
    val units: MutableList<UnitState>,
    /** Sorted by id. */
    val projectiles: MutableList<Projectile>,
    nav: Navigation,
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
    /** What the battle is fought on now: the arena of the definition, until a ruin is raised (engine.md §12). */
    var arena: ArenaDef = definition.arena
        private set

    /** Of [arena]. */
    var nav: Navigation = nav
        private set

    /** In the order they were launched; only heroes launch any (OnlyHeroesLaunchBlazesRule). */
    val blazes: MutableList<Blaze> = ArrayList()

    private var lastProjectileId = 0

    /** The highest id ever given: ids are never reused. */
    private var lastUnitId = units.lastOrNull()?.id ?: 0

    /** Null outside a siege. */
    val siege: SiegeState? = definition.scenario.siege?.let(::SiegeState)

    /** Some enemies may then be out of reach, even on open ground. True as soon as some are to come. */
    val hasFlyingUnits: Boolean = units.any { it.def.flies } || definition.bringsFlyingUnits()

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

    /** Adds [terrain] to the arena: every way may have changed. */
    fun reshape(terrain: List<TerrainZone>) {
        arena = arena.with(terrain)
        nav = Navigation.of(arena)
        for (i in 0 until units.size) units[i].route.clear()
    }

    fun nextUnitId(): Int = ++lastUnitId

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
            UnitStateKind.IDLE -> u.waitingClip()

            UnitStateKind.KNOCKED_BACK -> u.def.animations.idle

            UnitStateKind.MOVING -> u.movingClip()

            UnitStateKind.WINDUP -> {
                val ability = checkNotNull(u.pendingAbility) { "WINDUP without pendingAbility" }
                u.def.abilities[ability].animation
            }

            UnitStateKind.DEAD -> u.def.animations.death

            UnitStateKind.CHARGING -> checkNotNull(chargeParams(u)) { "CHARGING without a charge ability" }.runAnimation

            UnitStateKind.RECOVER -> chargeParams(u)?.stopAnimation // otherwise the attack clip keeps playing
        }
        if (clip != null) play(u, clip)
        events += StateChanged(u.id, from, to)
    }

    /** The only way to change what [u] wants: a unit already MOVING takes the clip of its new behavior at once. */
    fun adopt(u: UnitState, behavior: BehaviorKind) {
        if (u.behavior == behavior) return
        u.behavior = behavior
        if (u.state == UnitStateKind.MOVING) switchClip(u, u.movingClip())
    }

    /** Like [play], but a clip already playing goes on. */
    fun switchClip(u: UnitState, clip: String) {
        if (u.animation != clip) play(u, clip)
    }

    /** Starts [clip] at this tick. */
    private fun play(u: UnitState, clip: String) {
        u.animation = clip
        u.animationStartTick = tick
    }

    private fun chargeParams(u: UnitState): ChargeParams? =
        u.pendingAbility?.let { u.def.abilities[it].params as? ChargeParams }

    private fun MatchDefinition.bringsFlyingUnits(): Boolean {
        val flying = unitTypes.filter { it.flies }.map { it.id }
        return Team.entries.any { team -> scenario.deployments(team).any { it.unit in flying } }
    }
}
