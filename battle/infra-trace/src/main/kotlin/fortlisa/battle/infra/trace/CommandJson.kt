package fortlisa.battle.infra.trace

import fortlisa.battle.application.replay.RecordedCommand
import fortlisa.battle.domain.api.ArmyOrder
import fortlisa.battle.domain.api.Command
import fortlisa.battle.domain.api.HeroStrike
import fortlisa.battle.domain.api.Interact
import fortlisa.battle.domain.api.JoinSiege
import fortlisa.battle.domain.api.LeaveSiege
import fortlisa.battle.domain.api.MoveHero
import fortlisa.battle.domain.api.OrderArmy
import fortlisa.battle.domain.api.StartBattle
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** A command of a replay (data-formats.md §Replay): `tick`, `playerId`, `type`, then its own keys. */
internal object CommandJson {
    private val COMMON = setOf("tick", "playerId", "type")

    fun write(recorded: RecordedCommand): JsonObject = buildJsonObject {
        val command = recorded.command
        put("tick", recorded.tick)
        put("playerId", command.playerId)
        put("type", typeOf(command))
        when (command) {
            is StartBattle, is JoinSiege, is LeaveSiege, is Interact -> Unit

            is MoveHero -> {
                put("x", command.x)
                put("z", command.z)
                put("elevation", command.elevation)
                put("yaw", command.yaw)
            }

            is HeroStrike -> put("ability", command.ability)

            is OrderArmy -> put("order", command.order.name.lowercase())
        }
    }

    /** Literals, those that [command] reads: renaming a class does not change the format. */
    private fun typeOf(command: Command): String = when (command) {
        is StartBattle -> "StartBattle"
        is JoinSiege -> "JoinSiege"
        is LeaveSiege -> "LeaveSiege"
        is MoveHero -> "MoveHero"
        is HeroStrike -> "HeroStrike"
        is OrderArmy -> "OrderArmy"
        is Interact -> "Interact"
    }

    fun read(fields: JsonFields): RecordedCommand = RecordedCommand(fields.int("tick"), command(fields))

    private fun command(fields: JsonFields): Command {
        val playerId = fields.int("playerId")
        return when (val type = fields.string("type")) {
            "StartBattle" -> StartBattle(playerId).also { fields.allowOnly(COMMON) }

            "JoinSiege" -> JoinSiege(playerId).also { fields.allowOnly(COMMON) }

            "LeaveSiege" -> LeaveSiege(playerId).also { fields.allowOnly(COMMON) }

            "Interact" -> Interact(playerId).also { fields.allowOnly(COMMON) }

            "MoveHero" -> {
                fields.allowOnly(COMMON + setOf("x", "z", "elevation", "yaw"))
                val elevation = fields.double("elevation")
                MoveHero(playerId, fields.double("x"), fields.double("z"), elevation, fields.double("yaw"))
            }

            "HeroStrike" -> {
                fields.allowOnly(COMMON + "ability")
                HeroStrike(playerId, fields.int("ability"))
            }

            "OrderArmy" -> {
                fields.allowOnly(COMMON + "order")
                OrderArmy(playerId, fields.enum("order", ArmyOrder.entries))
            }

            else -> fields.fail("type", "unknown command type '$type'")
        }
    }
}
