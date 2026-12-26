package fortlisa.battle.infra.trace

import fortlisa.battle.application.port.TeamStats
import fortlisa.battle.application.port.TraceHeader
import fortlisa.battle.domain.api.Afflicted
import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.BattleStarted
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.DebugInfo
import fortlisa.battle.domain.api.Died
import fortlisa.battle.domain.api.DwellingEvent
import fortlisa.battle.domain.api.Frightened
import fortlisa.battle.domain.api.Interacted
import fortlisa.battle.domain.api.KnockedBack
import fortlisa.battle.domain.api.MatchEnded
import fortlisa.battle.domain.api.MatchResult
import fortlisa.battle.domain.api.ProjectileExpired
import fortlisa.battle.domain.api.ProjectileLaunched
import fortlisa.battle.domain.api.ProjectileView
import fortlisa.battle.domain.api.Removed
import fortlisa.battle.domain.api.StateChanged
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitSpawned
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.TerrainZone
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.hash.StateHash
import fortlisa.battle.infra.trace.TraceNumbers.oneDecimal
import fortlisa.battle.infra.trace.TraceNumbers.threeDecimals
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** The lines of a trace (data-formats.md §Trace), as JSON trees; enumerations are written in lowercase. */
internal object TraceLines {
    private const val FORMAT = 1
    private val UNIT_TUPLE = listOf(
        "id", "team", "type", "x", "y", "z", "yaw", "state", "hp", "targetId", "animation", "animationStartTick",
        "behavior",
    )
    private val PROJECTILE_TUPLE = listOf("id", "ownerId", "targetId", "x", "y", "z")

    fun header(header: TraceHeader): JsonObject = buildJsonObject {
        put("type", "header")
        put("format", FORMAT)
        put("engineVersion", header.engineVersion)
        put("seed", header.seed)
        put("firstTick", header.firstTick)
        putJsonObject("scenario") {
            put("id", header.scenarioId)
            put("sha256", header.scenarioSha256)
        }
        put("arena", arena(header.definition.arena))
        putJsonObject("unitTypes") {
            for (unitDef in header.definition.unitTypes) put(unitDef.id, unitType(unitDef))
        }
        putJsonObject("schema") {
            put("unit", JsonArray(UNIT_TUPLE.map(::JsonPrimitive)))
            put("projectile", JsonArray(PROJECTILE_TUPLE.map(::JsonPrimitive)))
        }
    }

    fun tick(output: TickOutput): JsonObject = buildJsonObject {
        put("type", "tick")
        put("t", output.tick)
        put("phase", output.phase.name.lowercase())
        put("h", StateHash.toHex(output.stateHash))
        put("u", JsonArray(output.units.map(::unit)))
        put("p", JsonArray(output.projectiles.map(::projectile)))
        put("e", JsonArray(output.events.map(::event)))
    }

    fun debug(tick: Int, debug: DebugInfo): JsonObject = buildJsonObject {
        put("type", "debug")
        put("t", tick)
        putJsonArray("decisions") {
            for (decision in debug.decisions) {
                add(
                    tuple(
                        decision.unitId,
                        decision.chosenTargetId,
                        JsonArray(decision.topCandidates.map { tuple(it.id, threeDecimals(it.score)) }),
                        decision.chosenAbilityId,
                        JsonArray(decision.abilityUtilities.map { tuple(it.abilityId, threeDecimals(it.utility)) }),
                    ),
                )
            }
        }
        putJsonArray("steering") {
            for (steering in debug.steering) {
                add(
                    tuple(
                        steering.unitId,
                        threeDecimals(steering.desiredX),
                        threeDecimals(steering.desiredZ),
                        threeDecimals(steering.separationX),
                        threeDecimals(steering.separationZ),
                    ),
                )
            }
        }
    }

    fun end(result: MatchResult, stats: Map<Team, TeamStats>): JsonObject = buildJsonObject {
        put("type", "end")
        put("t", result.endTick)
        put("winner", result.winner?.let { JsonPrimitive(it.name.lowercase()) } ?: JsonNull)
        put("reason", result.reason.name.lowercase())
        putJsonObject("stats") {
            for (team in Team.entries) {
                val teamStats = stats.getValue(team)
                putJsonObject(team.name.lowercase()) {
                    put("survivors", teamStats.survivors)
                    put("damageDealt", threeDecimals(teamStats.damageDealt))
                    put("kills", teamStats.kills)
                }
            }
        }
    }

    private fun arena(arena: ArenaDef): JsonObject = buildJsonObject {
        put("id", arena.id)
        putJsonObject("size") {
            put("x", arena.sizeX)
            put("z", arena.sizeZ)
        }
        put("floorY", arena.floorY)
        put("floorBlock", arena.floorBlock)
        putJsonObject("border") {
            put("block", arena.borderBlock)
            put("height", arena.borderHeight)
        }
        putJsonObject("deployZones") {
            for (team in Team.entries) put(team.name.lowercase(), cellRect(arena.deployZones.getValue(team)))
        }
        putJsonArray("terrain") {
            for (zone in arena.terrain) add(terrainZone(zone))
        }
    }

    private fun terrainZone(zone: TerrainZone): JsonObject = buildJsonObject {
        put("type", zone.terrain.name.lowercase())
        for ((key, bound) in cellRect(zone.cells)) put(key, bound)
        zone.height?.let { put("height", it) }
    }

    private fun cellRect(rect: CellRect): JsonObject = buildJsonObject {
        put("minX", rect.minX)
        put("maxX", rect.maxX)
        put("minZ", rect.minZ)
        put("maxZ", rect.maxZ)
    }

    private fun unitType(unitDef: UnitDef): JsonObject = buildJsonObject {
        put("radius", threeDecimals(unitDef.radius))
        put("maxHp", oneDecimal(unitDef.hp))
        put("tags", JsonArray(unitDef.tags.sortedBy { it.ordinal }.map { JsonPrimitive(it.name.lowercase()) }))
        put("preferredRange", unitDef.preferredRange?.let { JsonPrimitive(threeDecimals(it)) } ?: JsonNull)
        putJsonArray("abilities") {
            for (ability in unitDef.abilities) {
                add(
                    buildJsonObject {
                        put("id", ability.id)
                        put("kind", ability.kind)
                        put("range", threeDecimals(ability.range))
                    },
                )
            }
        }
    }

    private fun unit(unit: UnitView): JsonArray = tuple(
        unit.id,
        unit.team.name.lowercase(),
        unit.type,
        threeDecimals(unit.x),
        threeDecimals(unit.y),
        threeDecimals(unit.z),
        threeDecimals(unit.yaw),
        unit.state.name.lowercase(),
        oneDecimal(unit.hp),
        unit.targetId,
        unit.animation,
        unit.animationStartTick,
        unit.behavior.name.lowercase(),
    )

    private fun projectile(projectile: ProjectileView): JsonArray = tuple(
        projectile.id,
        projectile.ownerId,
        projectile.targetId,
        threeDecimals(projectile.x),
        threeDecimals(projectile.y),
        threeDecimals(projectile.z),
    )

    private fun event(event: BattleEvent): JsonArray = when (event) {
        BattleStarted -> tuple("BattleStarted")

        is UnitSpawned -> tuple("UnitSpawned", event.unitId)

        is StateChanged -> tuple("StateChanged", event.unitId, event.from.name.lowercase(), event.to.name.lowercase())

        is AttackStarted -> tuple("AttackStarted", event.unitId, event.targetId, event.abilityId)

        is ProjectileLaunched -> tuple("ProjectileLaunched", event.projectileId, event.ownerId, event.targetId)

        is ProjectileExpired -> tuple("ProjectileExpired", event.projectileId)

        is Damaged -> tuple(
            "Damaged",
            event.sourceId,
            event.targetId,
            oneDecimal(event.amount),
            event.type.name.lowercase(),
            oneDecimal(event.hpAfter),
        )

        is KnockedBack -> tuple(
            "KnockedBack",
            event.unitId,
            event.sourceId,
            threeDecimals(event.dirX),
            threeDecimals(event.dirZ),
            threeDecimals(event.distance),
            event.ticks,
        )

        is Frightened -> tuple("Frightened", event.unitId, event.sourceId, event.ticks)

        is DwellingEvent -> dwellingEvent(event)

        is Died -> tuple("Died", event.unitId, event.killerId)

        is Removed -> tuple("Removed", event.unitId)

        is MatchEnded -> tuple("MatchEnded", event.winner?.name?.lowercase(), event.reason.name.lowercase())
    }
}

private fun dwellingEvent(event: DwellingEvent): JsonArray = when (event) {
    is Interacted -> tuple("Interacted", event.unitId, event.action.name.lowercase(), event.subject)

    is Afflicted -> tuple(
        "Afflicted",
        event.unitId,
        event.sourceId,
        event.affliction.name.lowercase(),
        event.ticks,
    )
}
