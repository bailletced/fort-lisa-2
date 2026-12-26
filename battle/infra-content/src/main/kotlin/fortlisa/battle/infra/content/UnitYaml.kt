package fortlisa.battle.infra.content

import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.UnitTag
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.AnimationSet
import fortlisa.battle.domain.def.BlazeParams
import fortlisa.battle.domain.def.ChargeParams
import fortlisa.battle.domain.def.CleaveParams
import fortlisa.battle.domain.def.DamageDef
import fortlisa.battle.domain.def.KindParams
import fortlisa.battle.domain.def.KnockbackDef
import fortlisa.battle.domain.def.MeleeParams
import fortlisa.battle.domain.def.RangedParams
import fortlisa.battle.domain.def.TargetingDef
import fortlisa.battle.domain.def.TerrorParams
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.def.UtilityDef

/** `data/units/<id>.yaml` → [UnitDef] (data-formats.md §Unité). */
internal object UnitYaml {
    private val ID = Regex("[a-z_]+")
    private const val DEFAULT_DEATH_TICKS = 30
    private const val MAX_RADIUS = 3.0
    private const val MAX_SPEED = 20.0
    private const val FULL_TURN = 360.0
    private const val DEFAULT_UTILITY_BASE = 1.0

    private const val MELEE_STRIKE = "melee_strike"
    private const val RANGED_SHOT = "ranged_shot"
    private const val CLEAVE_KNOCKBACK = "cleave_knockback"
    private const val CHARGE = "charge"
    private const val TERROR_WAVE = "terror_wave"
    private const val BLAZE = "blaze"

    private val UNIT_KEYS = listOf(
        "id", "model", "tags", "cost", "hp", "radius", "speed", "armor", "preferredRange",
        "targeting", "deathTicks", "animations", "abilities", "perception", "behaviors",
        "traversal", "altitude", "steady",
    )
    private val ABILITY_KEYS = listOf(
        "id",
        "kind",
        "range",
        "windupTicks",
        "recoverTicks",
        "cooldownTicks",
        "animation",
        "utility",
        "heightRange",
        "next",
    )

    /** Keys of some kinds only, forbidden for the others. */
    private val KIND_KEYS: Map<String, List<String>> = mapOf(
        MELEE_STRIKE to listOf("damage", "bonus"),
        RANGED_SHOT to listOf("damage", "bonus", "projectile"),
        CLEAVE_KNOCKBACK to listOf("damage", "bonus", "arc", "maxTargets", "knockback"),
        CHARGE to listOf("damage", "bonus", "charge", "knockback"),
        TERROR_WAVE to listOf("fearTicks"),
        BLAZE to listOf("damage", "bonus", "blaze", "knockback"),
    )

    fun read(fields: YamlFields): UnitDef {
        fields.allowOnly(UNIT_KEYS)
        val id = fields.required("id").string(ID)
        val model = fields.required("model").string()
        val tags = readTags(fields)
        val cost = fields.required("cost").int(Bound.atLeast(1.0))
        val hp = fields.required("hp").double(Bound.above(0.0))
        val radius = fields.required("radius").double(Bound.aboveUpTo(0.0, MAX_RADIUS))
        val speed = fields.required("speed").double(Bound.aboveUpTo(0.0, MAX_SPEED))
        val armor = fields.enumDoubles("armor", DamageType.entries, "damage type", Bound.atLeastBelow(0.0, 1.0))
        val targeting = readTargeting(fields)
        val deathTicks = fields.optional("deathTicks")?.int(Bound.atLeast(1.0)) ?: DEFAULT_DEATH_TICKS
        val animations = readAnimations(fields.required("animations").fields())
        val abilities = readAbilities(fields)
        val smallestRange = abilities.minOf { it.range }
        val preferredRange = fields.optional("preferredRange")?.double(
            Bound("> 0 and < the smallest ability range (${Bound.format(smallestRange)})") {
                it > 0.0 && it < smallestRange
            },
        )
        return UnitDef(
            id = id, model = model, tags = tags, cost = cost, hp = hp, radius = radius, speed = speed,
            armor = armor, preferredRange = preferredRange, targeting = targeting, abilities = abilities,
            animations = animations, deathTicks = deathTicks,
            perception = BehaviorYaml.readPerception(fields), behaviors = BehaviorYaml.readBehaviors(fields),
            traversal = TraversalYaml.readTraversal(fields), altitude = TraversalYaml.readAltitude(fields),
            isSteady = fields.optional("steady")?.boolean() ?: false,
        )
    }

    /** In the declaration order of [UnitTag], whatever the file order. */
    private fun readTags(fields: YamlFields): Set<UnitTag> {
        val items = fields.optional("tags")?.items() ?: return emptySet()
        val tags = items.mapIndexed { index, item ->
            val tag = item.enumValue(UnitTag.entries, "tag")
            if (items.take(index).any { it.string() == item.string() }) {
                fields.fail(item.keyPath, "duplicate tag '${item.string()}'")
            }
            tag
        }
        return UnitTag.entries.filter { it in tags }.toSet()
    }

    private fun readTargeting(fields: YamlFields): TargetingDef {
        val targeting = fields.optional("targeting")?.fields() ?: return TargetingDef(emptyMap())
        targeting.allowOnly(listOf("preferTags"))
        return TargetingDef(targeting.enumDoubles("preferTags", UnitTag.entries, "tag", Bound.atLeast(0.0)))
    }

    private fun readAnimations(animations: YamlFields): AnimationSet {
        animations.allowOnly(listOf("idle", "move", "death", "flee", "climb", "swim"))
        return AnimationSet(
            idle = animations.required("idle").string(),
            move = animations.required("move").string(),
            death = animations.required("death").string(),
            flee = animations.required("flee").string(),
            climb = animations.optional("climb")?.string(),
            swim = animations.optional("swim")?.string(),
        )
    }

    private fun readAbilities(fields: YamlFields): List<AbilityDef> {
        val items = fields.required("abilities").items()
        if (items.isEmpty()) fields.fail(fields.keyPath("abilities"), "at least one ability is required")
        val abilities = items.map { readAbility(it.fields()) }
        abilities.forEachIndexed { index, ability ->
            if (abilities.take(index).any { it.id == ability.id }) {
                fields.fail("${items[index].keyPath}.id", "duplicate ability id '${ability.id}'")
            }
            if (ability.next != null && abilities.none { it.id == ability.next }) {
                fields.fail("${items[index].keyPath}.next", "unknown ability '${ability.next}'")
            }
        }
        return abilities
    }

    private fun readAbility(ability: YamlFields): AbilityDef {
        ability.allowOnly(ABILITY_KEYS + KIND_KEYS.values.flatten())
        val id = ability.required("id").string()
        val kind = ability.required("kind").string()
        if (kind !in KIND_KEYS) {
            val expected = KIND_KEYS.keys.joinToString()
            ability.fail(ability.keyPath("kind"), "unknown kind '$kind' (expected one of $expected)")
        }
        val ownKeys = KIND_KEYS.getValue(kind)
        val forbidden = KIND_KEYS.values.flatten().firstOrNull { it !in ownKeys && ability.contains(it) }
        if (forbidden != null) {
            val kinds = KIND_KEYS.filterValues { forbidden in it }.keys.joinToString()
            ability.fail(ability.keyPath(forbidden), "only allowed for kind $kinds")
        }
        val params = readParams(ability, kind)
        val windupTicks = ability.required("windupTicks").int(Bound.atLeast(1.0))
        return AbilityDef(
            id = id,
            kind = kind,
            range = ability.required("range").double(Bound.above(0.0)),
            windupTicks = windupTicks,
            recoverTicks = ability.required("recoverTicks").int(Bound.atLeast(1.0)),
            cooldownTicks = ability.required("cooldownTicks").int(
                Bound("≥ windupTicks ($windupTicks)") { it >= windupTicks },
            ),
            damage = if ("damage" in ownKeys) readDamage(ability.required("damage").fields()) else null,
            bonus = ability.enumDoubles("bonus", UnitTag.entries, "tag", Bound.atLeast(0.0)),
            animation = ability.required("animation").string(),
            utility = readUtility(ability),
            params = params,
            heightRange = HeightRangeYaml.read(ability) ?: params.defaultHeightRange,
            next = ability.optional("next")?.string(),
        )
    }

    private fun readDamage(damage: YamlFields): DamageDef {
        damage.allowOnly(listOf("type", "base"))
        return DamageDef(
            type = damage.required("type").enumValue(DamageType.entries, "damage type"),
            base = damage.required("base").double(Bound.above(0.0)),
        )
    }

    private fun readUtility(ability: YamlFields): UtilityDef {
        val utility = ability.optional("utility")?.fields() ?: return UtilityDef(DEFAULT_UTILITY_BASE, 0.0)
        utility.allowOnly(listOf("base", "perExtraTarget"))
        return UtilityDef(
            base = utility.optional("base")?.double() ?: DEFAULT_UTILITY_BASE,
            perExtraTarget = utility.optional("perExtraTarget")?.double() ?: 0.0,
        )
    }

    private fun readParams(ability: YamlFields, kind: String): KindParams = when (kind) {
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

        else -> error("kind '$kind' was checked by readAbility")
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
