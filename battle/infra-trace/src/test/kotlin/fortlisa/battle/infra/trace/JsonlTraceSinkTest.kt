package fortlisa.battle.infra.trace

import fortlisa.battle.application.port.TeamStats
import fortlisa.battle.application.port.TraceHeader
import fortlisa.battle.domain.api.Afflicted
import fortlisa.battle.domain.api.Affliction
import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.BattleStarted
import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.DebugInfo
import fortlisa.battle.domain.api.DecisionTrace
import fortlisa.battle.domain.api.Died
import fortlisa.battle.domain.api.EndReason
import fortlisa.battle.domain.api.Frightened
import fortlisa.battle.domain.api.HandAction
import fortlisa.battle.domain.api.Interacted
import fortlisa.battle.domain.api.KnockedBack
import fortlisa.battle.domain.api.MatchEnded
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.MatchResult
import fortlisa.battle.domain.api.ProjectileExpired
import fortlisa.battle.domain.api.ProjectileLaunched
import fortlisa.battle.domain.api.ProjectileView
import fortlisa.battle.domain.api.Removed
import fortlisa.battle.domain.api.ScoredAbility
import fortlisa.battle.domain.api.ScoredId
import fortlisa.battle.domain.api.StateChanged
import fortlisa.battle.domain.api.SteeringTrace
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitSpawned
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.TerrainZone
import fortlisa.battle.domain.fixtures.TestDefinitions
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.GZIPInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class JsonlTraceSinkTest {
    @TempDir
    lateinit var dir: Path

    private val sha = "4feefcf7f0d7745c8152eeee5f2b7901e64b01834047f2c0a3495dcd129c5efa"

    private val red = UnitView(
        id = 1, team = Team.RED, type = "footman", x = 10.0005, y = 65.0, z = 20.0004, yaw = -0.0005,
        state = UnitStateKind.WINDUP, hp = 119.95, maxHp = 120.0, targetId = 2, animation = "slash",
        animationStartTick = 2, behavior = BehaviorKind.ENGAGE,
    )

    private val blue = red.copy(
        id = 2,
        team = Team.BLUE,
        x = 53.4994,
        hp = 0.04,
        state = UnitStateKind.DEAD,
        targetId = null,
        behavior = BehaviorKind.FLEE,
    )

    private fun write(path: Path) {
        val sink = JsonlTraceSink(path)
        sink.header(TraceHeader("0.1.0", 1, "duel", sha, duel(), firstTick = 0))
        sink.tick(
            TickOutput(
                tick = 3,
                phase = MatchPhase.BATTLE,
                units = listOf(
                    red,
                    blue,
                ),
                projectiles = listOf(ProjectileView(4, 1, 2, x = 11.12345, y = 66.2, z = 20.5)),
                events = listOf(
                    BattleStarted,
                    UnitSpawned(1),
                    StateChanged(1, UnitStateKind.MOVING, UnitStateKind.KNOCKED_BACK),
                    AttackStarted(1, 2, "sword_slash"),
                    ProjectileLaunched(4, 1, 2),
                    ProjectileExpired(4),
                    Damaged(1, 2, amount = 12.85, type = DamageType.PIERCE, hpAfter = -0.25),
                    KnockedBack(2, 1, dirX = 0.70710678, dirZ = -0.70710678, distance = 3.0, ticks = 8),
                    Frightened(2, 1, ticks = 80),
                    Interacted(2, HandAction.RAISE_RUIN, subject = "breach"),
                    Afflicted(1, 2, Affliction.MARKED, ticks = 120),
                    Died(2, killerId = 1),
                    Died(3, killerId = null),
                    Removed(2),
                    MatchEnded(null, EndReason.TIMEOUT),
                ),
                stateHash = 0xa3f1L,
                debug = DebugInfo(
                    decisions = listOf(
                        DecisionTrace(
                            unitId = 1,
                            chosenTargetId = 2,
                            topCandidates = listOf(ScoredId(2, 42.24449)),
                            chosenAbilityId = "sword_slash",
                            abilityUtilities = listOf(ScoredAbility("sword_slash", 1.0)),
                        ),
                        DecisionTrace(3, null, emptyList(), null, emptyList()),
                    ),
                    steering = listOf(SteeringTrace(1, 0.2, 0.0, -0.0001, 0.0125)),
                ),
            ),
        )
        sink.end(
            MatchResult(Team.RED, endTick = 3, reason = EndReason.ELIMINATION),
            mapOf(
                Team.BLUE to TeamStats(survivors = 0, damageDealt = 0.0, kills = 0),
                Team.RED to TeamStats(survivors = 1, damageDealt = 2104.4567, kills = 1),
            ),
        )
        sink.close()
        sink.close()
    }

    private fun duel(): MatchDefinition {
        val pond = TerrainZone(Terrain.WATER, CellRect(minX = 30, maxX = 31, minZ = 1, maxZ = 9))
        val tower = TerrainZone(Terrain.TOWER, CellRect(minX = 30, maxX = 30, minZ = 4, maxZ = 5))
        val wall = TerrainZone(Terrain.WALL, CellRect(minX = 33, maxX = 33, minZ = 4, maxZ = 5), height = 3)
        return TestDefinitions.duel().let { it.copy(arena = it.arena.copy(terrain = listOf(pond, tower, wall))) }
    }

    @Test
    fun `every line is written with its tuples, enumerations in lowercase and numbers rounded half up`() {
        val path = dir.resolve("traces/duel.jsonl")

        write(path)

        val lines = Files.readAllLines(path)
        assertEquals(
            """{"type":"header","format":1,"engineVersion":"0.1.0","seed":1,"firstTick":0,""" +
                """"scenario":{"id":"duel","sha256":"$sha"},"arena":{"id":"flat-small","size":{"x":64,"z":40},""" +
                """"floorY":64,"floorBlock":"grass_block","border":{"block":"stone_bricks","height":2},""" +
                """"deployZones":{"red":{"minX":2,"maxX":18,"minZ":2,"maxZ":37},""" +
                """"blue":{"minX":45,"maxX":61,"minZ":2,"maxZ":37}},"terrain":[""" +
                """{"type":"water","minX":30,"maxX":31,"minZ":1,"maxZ":9},""" +
                """{"type":"tower","minX":30,"maxX":30,"minZ":4,"maxZ":5},""" +
                """{"type":"wall","minX":33,"maxX":33,"minZ":4,"maxZ":5,"height":3}]},"unitTypes":{""" +
                """"archer":{"radius":0.35,"maxHp":70.0,"tags":["infantry","ranged"],"preferredRange":9.0,""" +
                """"abilities":[{"id":"bow_shot","kind":"ranged_shot","range":10.0}]},""" +
                """"footman":{"radius":0.4,"maxHp":120.0,"tags":["infantry"],"preferredRange":null,""" +
                """"abilities":[{"id":"sword_slash","kind":"melee_strike","range":0.6}]},""" +
                """"pikeman":{"radius":0.4,"maxHp":110.0,"tags":["infantry"],"preferredRange":null,""" +
                """"abilities":[{"id":"pike_thrust","kind":"melee_strike","range":1.6}]},""" +
                """"troll":{"radius":1.2,"maxHp":600.0,"tags":["large"],"preferredRange":null,""" +
                """"abilities":[{"id":"troll_smash","kind":"cleave_knockback","range":1.5}]}},""" +
                """"schema":{"unit":["id","team","type","x","y","z","yaw","state","hp","targetId","animation",""" +
                """"animationStartTick","behavior"],"projectile":["id","ownerId","targetId","x","y","z"]}}""",
            lines[0],
        )
        // 10.0005 → 10.001 and 119.95 → 120.0: half up on the decimal value, not on the binary one.
        assertEquals(
            """{"type":"tick","t":3,"phase":"battle","h":"000000000000a3f1",""",
            lines[1].substringBefore("\"u\""),
        )
        assertEquals(
            """"u":[[1,"red","footman",10.001,65.0,20.0,-0.001,"windup",120.0,2,"slash",2,"engage"],""" +
                """[2,"blue","footman",53.499,65.0,20.0,-0.001,"dead",0.0,null,"slash",2,"flee"]],""" +
                """"p":[[4,1,2,11.123,66.2,20.5]],"e":[["BattleStarted"],["UnitSpawned",1],""" +
                """["StateChanged",1,"moving","knocked_back"],["AttackStarted",1,2,"sword_slash"],""" +
                """["ProjectileLaunched",4,1,2],["ProjectileExpired",4],["Damaged",1,2,12.9,"pierce",-0.3],""" +
                """["KnockedBack",2,1,0.707,-0.707,3.0,8],["Frightened",2,1,80],""" +
                """["Interacted",2,"raise_ruin","breach"],["Afflicted",1,2,"marked",120],["Died",2,1],""" +
                """["Died",3,null],["Removed",2],["MatchEnded",null,"timeout"]]}""",
            "\"u\"" + lines[1].substringAfter("\"u\""),
        )
        assertEquals(
            """{"type":"debug","t":3,"decisions":[[1,2,[[2,42.244]],"sword_slash",[["sword_slash",1.0]]],""" +
                """[3,null,[],null,[]]],"steering":[[1,0.2,0.0,0.0,0.013]]}""",
            lines[2],
        )
        assertEquals(
            """{"type":"end","t":3,"winner":"red","reason":"elimination","stats":""" +
                """{"red":{"survivors":1,"damageDealt":2104.457,"kills":1},""" +
                """"blue":{"survivors":0,"damageDealt":0.0,"kills":0}}}""",
            lines[3],
        )
        assertEquals(4, lines.size)
    }

    @Test
    fun `a sink closed before its header leaves no file`() {
        val path = dir.resolve("never/started.jsonl")

        JsonlTraceSink(path).close()

        assertFalse(Files.exists(path.parent))
    }

    @Test
    fun `a gz file holds the same lines, gzipped`() {
        val plain = dir.resolve("duel.jsonl")
        val gzipped = dir.resolve("duel.jsonl.gz")

        write(plain)
        write(gzipped)

        val unzipped = GZIPInputStream(Files.newInputStream(gzipped)).use { it.readBytes() }
        assertEquals(Files.readString(plain), unzipped.decodeToString())
    }
}
