package fortlisa.battle.domain.api

import fortlisa.battle.domain.combat.duoEscort
import fortlisa.battle.domain.combat.entry
import fortlisa.battle.domain.combat.escort
import fortlisa.battle.domain.combat.heroView
import fortlisa.battle.domain.combat.playUntil
import fortlisa.battle.domain.combat.setTheLight
import fortlisa.battle.domain.combat.useHands
import fortlisa.battle.domain.combat.walk
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.RuinDef
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.TerrainZone
import fortlisa.battle.domain.def.WaveDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals

class DeterminismTest {
    @Test
    fun `two runs of the same mixed match give identical hashes every tick`() {
        assertEquals(hashes(), hashes())
    }

    /** 10 ticks in DEPLOY, StartBattle, then 200 ticks (docs/test-strategy.md). */
    private fun hashes(): List<Long> {
        val match = Match(TestDefinitions.mixed(), seed = 42)
        val hashes = ArrayList<Long>()
        repeat(10) { hashes += match.step().stateHash }
        match.submit(StartBattle(0))
        repeat(200) { if (match.phase != MatchPhase.ENDED) hashes += match.step().stateHash }
        return hashes
    }

    @Test
    fun `two escorts played the same way, ruin and gift included, give identical hashes every tick`() {
        assertEquals(escortHashes(), escortHashes())
    }

    private fun escortHashes(): List<Long> {
        val fence = RuinDef(
            id = "fence",
            at = PlaceDef(47.0, 20.0),
            terrain = listOf(TerrainZone(Terrain.WALL, CellRect(40, 40, 15, 25), height = 3)),
            garrison = listOf(entry("archer", 50.0, 25.0)),
        )
        val dwelling = TestDefinitions.quietDwelling
            .copy(ruins = listOf(fence), garrison = listOf(entry("troll", 46.0, 14.0)))
        val waves = List(2) { WaveDef(restTicks = 60, army = listOf(entry("footman", 18.0, 14.0, count = 3))) }
        val match = duoEscort(TestDefinitions.dwelling(waves, dwelling))
        val hashes = mutableListOf(match.setTheLight().stateHash)
        match.walk(48.0, 20.0)
        val raised = match.useHands()
        assertEquals(listOf("fence"), raised.escort.raisedRuins)
        hashes += match.playUntil { it.heroView().offer.isNotEmpty() }.stateHash
        match.walk(56.0, 12.0)
        assertEquals(1, match.useHands().heroView().gifts.size)
        repeat(300) {
            match.submit(HeroStrike(7, HeroStrike.BLOW))
            if (match.phase != MatchPhase.ENDED) hashes += match.step().stateHash
        }
        return hashes
    }
}
