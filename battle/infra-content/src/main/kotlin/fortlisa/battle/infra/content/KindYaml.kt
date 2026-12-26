package fortlisa.battle.infra.content

import fortlisa.battle.domain.def.BlazeParams
import fortlisa.battle.domain.def.ChargeParams
import fortlisa.battle.domain.def.CleaveParams
import fortlisa.battle.domain.def.KindParams
import fortlisa.battle.domain.def.KnockbackDef
import fortlisa.battle.domain.def.MeleeParams
import fortlisa.battle.domain.def.RangedParams
import fortlisa.battle.domain.def.TerrorParams

/** What the kind of an ability adds to it (data-formats.md §Unité). */
internal object KindYaml {
    const val MAX_SPEED = 20.0
    private const val FULL_TURN = 360.0

    private const val MELEE_STRIKE = "melee_strike"
    private const val RANGED_SHOT = "ranged_shot"
    private const val CLEAVE_KNOCKBACK = "cleave_knockback"
    private const val CHARGE = "charge"
    private const val TERROR_WAVE = "terror_wave"
    private const val BLAZE = "blaze"

    /** Keys of some kinds only, forbidden for the others. */
    val KEYS: Map<String, List<String>> = mapOf(
        MELEE_STRIKE to listOf("damage", "bonus"),
        RANGED_SHOT to listOf("damage", "bonus", "projectile"),
        CLEAVE_KNOCKBACK to listOf("damage", "bonus", "arc", "maxTargets", "knockback"),
        CHARGE to listOf("damage", "bonus", "charge", "knockback"),
        TERROR_WAVE to listOf("fearTicks"),
        BLAZE to listOf("damage", "bonus", "blaze", "knockback"),
    )

    fun read(ability: YamlFields, kind: String): KindParams = when (kind) {
        MELEE_STRIKE -> MeleeParams

        RANGED_SHOT -> {
            val projectile = ability.required("projectile").fields()
            projectile.allowOnly(listOf("speed"))
            RangedParams(projectileSpeed = projectile.required("speed").double(Bound.above(0.0)))
        }

        CLEAVE_KNOCKBACK -> CleaveParams(
            arcDegrees = ability.required("arc").double(Bound.aboveUpTo(0.0, FULL_TURN)),
            maxTargets = ability.required("maxTargets").int(Bound.atLeast(1.0)),
            knockback = if (ability.contains("knockback")) readKnockback(ability) else null,
        )

        CHARGE -> readCharge(ability)

        TERROR_WAVE -> TerrorParams(fearTicks = ability.required("fearTicks").int(Bound.atLeast(1.0)))

        BLAZE -> readBlaze(ability)

        else -> error("kind '$kind' was checked by UnitYaml")
    }

    private fun readCharge(ability: YamlFields): ChargeParams {
        val charge = ability.required("charge").fields()
        charge.allowOnly(listOf("minRange", "speed", "overrun", "run", "stop"))
        val range = ability.required("range").double()
        return ChargeParams(
            minRange = charge.required("minRange").double(
                Bound("≥ 0 and < range (${Bound.format(range)})") { it in 0.0..<range },
            ),
            speed = charge.required("speed").double(Bound.aboveUpTo(0.0, MAX_SPEED)),
            overrun = charge.required("overrun").double(Bound.atLeast(0.0)),
            runAnimation = charge.required("run").string(),
            stopAnimation = charge.required("stop").string(),
            knockback = readKnockback(ability),
        )
    }

    private fun readBlaze(ability: YamlFields): BlazeParams {
        val blaze = ability.required("blaze").fields()
        blaze.allowOnly(listOf("speed", "width"))
        return BlazeParams(
            speed = blaze.required("speed").double(Bound.above(0.0)),
            width = blaze.required("width").double(Bound.above(0.0)),
            knockback = readKnockback(ability),
        )
    }

    private fun readKnockback(ability: YamlFields): KnockbackDef {
        val knockback = ability.required("knockback").fields()
        knockback.allowOnly(listOf("distance", "height", "ticks"))
        return KnockbackDef(
            distance = knockback.required("distance").double(Bound.above(0.0)),
            height = knockback.required("height").double(Bound.atLeast(0.0)),
            ticks = knockback.required("ticks").int(Bound.atLeast(1.0)),
        )
    }
}
