package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.api.Match
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.MeleeParams
import fortlisa.battle.domain.def.RangedParams
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.nav.Navigation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AbilitiesMatchAKnownKindRuleTest {
    @Test
    fun `the four units of J1 use known kinds with their params`() {
        AbilitiesMatchAKnownKindRule().check(TestDefinitions.mixed(), Navigation.of(TestDefinitions.flatSmall))
    }

    @Test
    fun `an unknown kind is refused`() {
        val sword = TestDefinitions.footman.abilities[0]
        val error = violation(TestDefinitions.footman.copy(abilities = listOf(sword.copy(kind = "fireball"))))

        assertEquals("unknown kind 'fireball' for ability 'sword_slash' of 'footman'", error.message)
    }

    @Test
    fun `a kind with the params of another kind is refused`() {
        val sword = TestDefinitions.footman.abilities[0]
        val bow = TestDefinitions.archer.abilities[0]
        val smash = TestDefinitions.troll.abilities[0]
        val (_, charge, terror) = TestDefinitions.rider.abilities

        for (wrong in listOf(
            sword.copy(params = RangedParams(20.0)),
            bow.copy(params = MeleeParams),
            smash.copy(params = MeleeParams),
            charge.copy(params = MeleeParams),
            terror.copy(params = MeleeParams),
        )) {
            val error = violation(TestDefinitions.footman.copy(abilities = listOf(wrong)))
            assertEquals("AbilitiesMatchAKnownKindRule", error.rule)
        }
    }

    @Test
    fun `a kind that deals damage needs some, terror_wave takes none`() {
        val sword = TestDefinitions.footman.abilities[0]
        val terror = TestDefinitions.rider.abilities[2]
        val accepted = withFootman(TestDefinitions.footman.copy(abilities = listOf(terror)))
        AbilitiesMatchAKnownKindRule().check(accepted, Navigation.of(accepted.arena))

        for (wrong in listOf(sword.copy(damage = null), terror.copy(damage = sword.damage))) {
            val error = violation(TestDefinitions.footman.copy(abilities = listOf(wrong)))
            assertEquals("AbilitiesMatchAKnownKindRule", error.rule)
        }
    }

    @Test
    fun `a Match refuses an unknown kind at construction`() {
        val sword = TestDefinitions.footman.abilities[0]
        val definition = withFootman(TestDefinitions.footman.copy(abilities = listOf(sword.copy(kind = "fireball"))))

        val error = assertFailsWith<InvalidMatchDefinition> {
            Match(definition, seed = 1)
        }

        assertEquals("AbilitiesMatchAKnownKindRule", error.rule)
    }

    private fun violation(footman: UnitDef): InvalidMatchDefinition = assertFailsWith<InvalidMatchDefinition> {
        val definition = withFootman(footman)
        AbilitiesMatchAKnownKindRule().check(definition, Navigation.of(definition.arena))
    }

    private fun withFootman(footman: UnitDef): MatchDefinition = TestDefinitions.duel().let { duel ->
        duel.copy(unitTypes = duel.unitTypes.map { if (it.id == footman.id) footman else it })
    }
}
