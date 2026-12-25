package fortlisa.battle.infra.content

import fortlisa.battle.application.reader.ContentException
import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.AnimationSet
import fortlisa.battle.domain.def.ChargeParams
import fortlisa.battle.domain.def.DamageDef
import fortlisa.battle.domain.def.KnockbackDef
import fortlisa.battle.domain.def.MeleeParams
import fortlisa.battle.domain.def.TargetingDef
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.def.UtilityDef
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** data-formats.md §Validation des modèles. */
class ModelValidatorTest {
    @TempDir
    lateinit var models: Path

    /** A footman whose sword_slash has an 8-tick windup and plays the clip `slash`. */
    private val footman = UnitDef(
        id = "footman", model = "footman", tags = emptySet(), cost = 10, hp = 120.0, radius = 0.4, speed = 4.0,
        armor = emptyMap(), preferredRange = null, targeting = TargetingDef(emptyMap()),
        abilities = listOf(
            AbilityDef(
                id = "sword_slash", kind = "melee_strike", range = 0.6, windupTicks = 8, recoverTicks = 6,
                cooldownTicks = 20, damage = DamageDef(DamageType.HACK, 16.0), bonus = emptyMap(),
                animation = "slash", utility = UtilityDef(1.0, 0.0), params = MeleeParams,
            ),
        ),
        animations = AnimationSet(idle = "idle", move = "walk", death = "death", flee = "flee"), deathTicks = 30,
    )

    private fun writeModel(clips: Map<String, Double>) {
        models.createDirectories()
        val animations = clips.entries.joinToString(",") { (name, length) ->
            """{"uuid":"$name-uuid","name":"$name","loop":"once","length":$length,"animators":{}}"""
        }
        models.resolve("footman.bbmodel").writeText("""{"meta":{"format_version":"4.10"},"animations":[$animations]}""")
    }

    private val allClips = mapOf(
        "idle" to 1.0,
        "walk" to 1.0,
        "death" to 1.5,
        "flee" to 0.5,
        "hit" to 0.25,
        "slash" to 0.7,
    )

    @Test
    fun `a model with every clip, of the expected lengths, passes`() {
        // slash lasts 0.7 s = 14 ticks, windup and recover; death 1.5 s = 30 ticks.
        writeModel(allClips)

        ModelValidator(models, requireModels = true, warn = {}).validate("units/footman.yaml", footman)
    }

    @Test
    fun `a missing model is only a warning while requireModels is false`() {
        val warnings = mutableListOf<String>()

        ModelValidator(models, requireModels = false, warn = { warnings += it }).validate("units/footman.yaml", footman)

        assertEquals(1, warnings.size)
        assertTrue("footman.bbmodel" in warnings.single(), warnings.single())
    }

    @Test
    fun `a missing model is an error once requireModels is true`() {
        val error = assertFailsWith<ContentException> {
            ModelValidator(models, requireModels = true, warn = {}).validate("units/footman.yaml", footman)
        }

        assertEquals("units/footman.yaml", error.file)
        assertEquals("model", error.key)
    }

    @Test
    fun `a clip referenced by the unit must exist in the model`() {
        writeModel(allClips - "walk")

        val error = assertFailsWith<ContentException> {
            ModelValidator(models, requireModels = false, warn = {}).validate("units/footman.yaml", footman)
        }

        assertEquals("units/footman.yaml", error.file)
        assertEquals("animations.move", error.key)
    }

    @Test
    fun `the climb and swim clips must exist in the model if the unit names them`() {
        writeModel(allClips + ("climb" to 0.6))
        val climber = footman.copy(animations = footman.animations.copy(climb = "climb"))
        val swimmer = footman.copy(animations = footman.animations.copy(climb = "climb", swim = "swim"))
        val validator = ModelValidator(models, requireModels = true, warn = {})

        validator.validate("units/footman.yaml", climber)
        val error = assertFailsWith<ContentException> { validator.validate("units/footman.yaml", swimmer) }

        assertEquals("animations.swim", error.key)
    }

    @Test
    fun `a charge also needs its run and stop clips`() {
        val params = ChargeParams(
            minRange = 5.0,
            speed = 14.0,
            overrun = 3.0,
            runAnimation = "gallop",
            stopAnimation = "halt",
            knockback = KnockbackDef(3.0, 1.0, 9),
        )
        val rider = footman.copy(abilities = listOf(footman.abilities[0].copy(kind = "charge", params = params)))
        val validator = ModelValidator(models, requireModels = false, warn = {})
        fun missingKey() = assertFailsWith<ContentException> { validator.validate("units/footman.yaml", rider) }.key

        writeModel(allClips)
        assertEquals("abilities[0].charge.run", missingKey())
        writeModel(allClips + ("gallop" to 0.5))
        assertEquals("abilities[0].charge.stop", missingKey())
        // The start clip lasts the windup (8 ticks), the stop clip the recover (6 ticks).
        writeModel(allClips + mapOf("gallop" to 0.5, "halt" to 0.4, "slash" to 0.4))
        assertEquals("abilities[0].recoverTicks", missingKey())
        writeModel(allClips + mapOf("gallop" to 0.5, "halt" to 0.3))
        assertEquals("abilities[0].windupTicks", missingKey())
        writeModel(allClips + mapOf("gallop" to 0.5, "halt" to 0.3, "slash" to 0.4))
        validator.validate("units/footman.yaml", rider)
    }

    @Test
    fun `the hit clip is required even though no key names it`() {
        writeModel(allClips - "hit")

        val error = assertFailsWith<ContentException> {
            ModelValidator(models, requireModels = false, warn = {}).validate("units/footman.yaml", footman)
        }

        assertTrue("'hit'" in error.message.orEmpty(), error.message)
    }

    @Test
    fun `an attack clip that does not last the windup and the recover is rejected`() {
        // 0.6 s × 20 = 12 ticks for 8 + 6: a model made for another timing, whose blade lands off the damage.
        writeModel(allClips + ("slash" to 0.6))

        val error = assertFailsWith<ContentException> {
            ModelValidator(models, requireModels = false, warn = {}).validate("units/footman.yaml", footman)
        }

        assertEquals("abilities[0].windupTicks", error.key)
    }

    @Test
    fun `a death clip that does not last deathTicks is rejected`() {
        writeModel(allClips + ("death" to 1.0))

        val error = assertFailsWith<ContentException> {
            ModelValidator(models, requireModels = false, warn = {}).validate("units/footman.yaml", footman)
        }

        assertEquals("deathTicks", error.key)
    }

    @Test
    fun `a model that is not JSON names the model file`() {
        models.createDirectories()
        models.resolve("footman.bbmodel").writeText("{ not json")

        val error = assertFailsWith<ContentException> {
            ModelValidator(models, requireModels = false, warn = {}).validate("units/footman.yaml", footman)
        }

        assertEquals(models.resolve("footman.bbmodel").toString(), error.file)
    }

    @Test
    fun `a clip without a numeric length is malformed`() {
        models.createDirectories()
        models.resolve("footman.bbmodel").writeText("""{"animations":[{"name":"idle","length":"long"}]}""")

        val error = assertFailsWith<ContentException> {
            ModelValidator(models, requireModels = false, warn = {}).validate("units/footman.yaml", footman)
        }

        assertEquals("animations[0].length", error.key)
    }
}
