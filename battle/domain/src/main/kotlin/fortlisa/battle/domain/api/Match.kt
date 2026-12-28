package fortlisa.battle.domain.api

import fortlisa.battle.domain.combat.AbilitySystem
import fortlisa.battle.domain.combat.BlazeSystem
import fortlisa.battle.domain.combat.DeathSystem
import fortlisa.battle.domain.combat.DecisionSystem
import fortlisa.battle.domain.combat.EndSystem
import fortlisa.battle.domain.combat.ProjectileSystem
import fortlisa.battle.domain.combat.SiegeSystem
import fortlisa.battle.domain.combat.atHand
import fortlisa.battle.domain.combat.isFollowed
import fortlisa.battle.domain.combat.light
import fortlisa.battle.domain.combat.livingAttackers
import fortlisa.battle.domain.core.Blaze
import fortlisa.battle.domain.core.DwellingState
import fortlisa.battle.domain.core.SiegeState
import fortlisa.battle.domain.core.TickSystem
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.core.WorldFactory
import fortlisa.battle.domain.core.apply
import fortlisa.battle.domain.def.BlazeParams
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.hash.StateHash
import fortlisa.battle.domain.movement.MovementSystem
import fortlisa.battle.domain.spatial.SpatialSystem

/** Aggregate root. The constructor validates the definition (engine.md §4) and throws InvalidMatchDefinition. */
class Match(definition: MatchDefinition, seed: Long, debug: Boolean = false) : MatchView {
    private val world: World = WorldFactory.create(definition, seed, debug)

    /** The end of phase 1, then phases 2 to 8, in the frozen order of contracts.md C1b. */
    private val systems: List<TickSystem> = listOf(
        SiegeSystem(),
        SpatialSystem(),
        DecisionSystem(),
        AbilitySystem(),
        ProjectileSystem(),
        BlazeSystem(),
        MovementSystem(),
        DeathSystem(),
        EndSystem(),
    )
    private val pending = ArrayList<Command>()

    override val tick: Int get() = world.tick
    override val phase: MatchPhase get() = world.phase
    override val battleStartTick: Int? get() = world.battleStartTick
    override var stateHash: Long = 0L
        private set
    override val result: MatchResult? get() = world.result

    /** Applied at the next step(), in submission order. */
    fun submit(command: Command) {
        pending += command
    }

    /** One tick, in the immutable order of engine.md §2. */
    fun step(): TickOutput {
        check(world.phase != MatchPhase.ENDED) { "step() after the match ended (tick ${world.tick})" }
        // Phase 0
        world.events.clear()
        world.tick += 1
        for (i in 0 until world.units.size) world.units[i].stateTicks += 1
        // Phase 1
        if (world.tick == 0) {
            for (i in 0 until world.units.size) world.events += UnitSpawned(world.units[i].id)
        }
        applyCommands()
        // Phases 2–8 run from the very tick StartBattle is applied.
        if (world.phase == MatchPhase.BATTLE) {
            for (i in 0 until systems.size) systems[i].run(world)
        }
        // Phase 9
        stateHash = StateHash.of(world)
        return output()
    }

    private fun applyCommands() {
        for (i in 0 until pending.size) {
            when (val command = pending[i]) {
                is StartBattle -> if (world.phase == MatchPhase.DEPLOY) {
                    world.phase = MatchPhase.BATTLE
                    world.battleStartTick = world.tick
                    world.events += BattleStarted
                }

                is SiegeCommand -> world.apply(command)
            }
        }
        pending.clear()
    }

    private fun output(): TickOutput = TickOutput(
        tick = world.tick,
        phase = world.phase,
        units = world.units.map { u ->
            UnitView(
                id = u.id,
                team = u.team,
                type = u.def.id,
                x = u.x,
                y = u.y,
                z = u.z,
                yaw = u.yaw,
                state = u.state,
                hp = u.hp,
                maxHp = u.def.hp,
                targetId = u.targetId,
                animation = u.animation,
                animationStartTick = u.animationStartTick,
                behavior = u.behavior,
            )
        },
        projectiles = world.projectiles.map { p -> ProjectileView(p.id, p.ownerId, p.targetId, p.x, p.y, p.z) },
        events = world.events.toList(),
        stateHash = stateHash,
        // WorldFactory installs a RecordingDebugCollector iff debug, so the cast cannot fail.
        debug = (world.debug as RecordingDebugCollector?)?.drain(),
        siege = world.siege?.let(::viewOf),
    )

    private fun viewOf(siege: SiegeState): SiegeView = SiegeView(
        wave = siege.wavesSent,
        waveCount = siege.def.waves.size,
        enemies = world.livingAttackers(),
        restTicks = siege.restTicks,
        order = siege.order,
        heroes = siege.heroes.map { hero ->
            val cooldowns = hero.unitId?.let { world.unit(it) }?.cooldowns?.toList().orEmpty()
            HeroView(
                playerId = hero.playerId,
                unitId = hero.unitId,
                respawnTicks = hero.respawnTicks,
                cooldowns = cooldowns,
                atHand = world.atHand(hero)?.view,
                weapon = hero.weapon,
                gifts = hero.gifts.toList(),
                offer = hero.offer,
            )
        },
        dwelling = siege.dwelling?.let(::viewOf),
        blazes = world.blazes.map(::viewOf),
    )

    private fun viewOf(blaze: Blaze): BlazeView {
        val params = blaze.owner.def.abilities[blaze.ability].params as BlazeParams
        val y = world.arena.floorY + 1.0 + blaze.footing.height
        return BlazeView(blaze.owner.id, blaze.x, y, blaze.z, blaze.dirX, blaze.dirZ, params.width)
    }

    private fun viewOf(dwelling: DwellingState): DwellingView = DwellingView(
        lightId = world.light()?.id,
        isLightSet = dwelling.isLightSet,
        isLightFollowed = world.light()?.let(world::isFollowed) ?: false,
        shards = dwelling.shards,
        shardsLeft = dwelling.shardsLeft.toList(),
        raisedRuins = dwelling.raisedRuins.toList(),
    )
}
