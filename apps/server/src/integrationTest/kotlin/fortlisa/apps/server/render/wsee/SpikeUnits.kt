package fortlisa.apps.server.render.wsee

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.api.UnitTag
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.AnimationSet
import fortlisa.battle.domain.def.DamageDef
import fortlisa.battle.domain.def.MeleeParams
import fortlisa.battle.domain.def.TargetingDef
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.def.UtilityDef
import java.nio.file.Path

/** The spike model and a footman-like unit that uses it (values of docs/data-formats.md §Les 4 unités). */
internal object SpikeUnits {
    const val TYPE = "spike_soldier"
    const val BONES = 8
    const val FLOOR_Y = 40

    // Clip lengths in spike_soldier.bbmodel, in ticks.
    const val SLASH_TICKS = 15
    const val HIT_TICKS = 5

    val bbmodelDir: Path = Path.of(checkNotNull(SpikeUnits::class.java.getResource("/render/wsee/bbmodel")).toURI())

    val spikeSoldier = UnitDef(
        id = TYPE, model = TYPE, tags = setOf(UnitTag.INFANTRY), cost = 10,
        hp = 120.0, radius = 0.4, speed = 4.0, armor = emptyMap(), preferredRange = null,
        targeting = TargetingDef(emptyMap()),
        abilities = listOf(
            AbilityDef(
                id = "sword_slash", kind = "melee_strike", range = 0.6,
                windupTicks = 8, recoverTicks = 6, cooldownTicks = 20,
                damage = DamageDef(DamageType.HACK, 16.0), bonus = emptyMap(), animation = "slash",
                utility = UtilityDef(base = 1.0, perExtraTarget = 0.0), params = MeleeParams,
            ),
        ),
        animations = AnimationSet(idle = "idle", move = "walk", death = "death"), deathTicks = 30,
    )

    /** A unit of the spike's values shown with [model], whose attack plays [attackClip]. */
    fun unitDef(model: String, attackClip: String) = spikeSoldier.copy(
        id = model,
        model = model,
        abilities = spikeSoldier.abilities.map { it.copy(animation = attackClip) },
    )

    /** A unit walking since tick 0; tests derive the other states with `copy(...)`. */
    fun view(id: Int, x: Double, z: Double) = UnitView(
        id = id, team = Team.RED, type = TYPE, x = x, y = FLOOR_Y + 1.0, z = z, yaw = 0.0,
        state = UnitStateKind.APPROACH, hp = spikeSoldier.hp, maxHp = spikeSoldier.hp, targetId = null,
        animation = "walk", animationStartTick = 0,
    )

    fun output(tick: Int, units: List<UnitView>, events: List<BattleEvent> = emptyList()) = TickOutput(
        tick = tick,
        phase = MatchPhase.BATTLE,
        units = units,
        projectiles = emptyList(),
        events = events,
        stateHash = 0L,
        debug = null,
    )
}
