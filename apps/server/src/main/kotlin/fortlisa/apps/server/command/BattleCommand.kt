package fortlisa.apps.server.command

import fortlisa.apps.server.runner.MatchRunner
import fortlisa.battle.domain.api.StartBattle
import net.minestom.server.command.builder.Command
import net.minestom.server.command.builder.arguments.ArgumentType

/**
 * `/battle start` drops StartBattle(0) in the queue; `/battle reset` asks for a new session with the same definition
 * and seed (architecture.md §Serveur; J1 has one player, `playerId = 0`).
 */
class BattleCommand(matchRunner: MatchRunner) : Command("battle") {
    init {
        addSyntax({ sender, _ ->
            matchRunner.currentPlan ?: return@addSyntax sender.sendMessage(NO_SCENARIO)
            matchRunner.submit(StartBattle(PLAYER_ID))
            sender.sendMessage("battle starting")
        }, ArgumentType.Literal("start"))
        addSyntax({ sender, _ ->
            val plan = matchRunner.currentPlan ?: return@addSyntax sender.sendMessage(NO_SCENARIO)
            matchRunner.replaceSession(plan.reset())
            sender.sendMessage("resetting ${plan.scenarioId}")
        }, ArgumentType.Literal("reset"))
    }

    private companion object {
        const val PLAYER_ID = 0
    }
}

internal const val NO_SCENARIO = "ERROR no scenario loaded: /scenario load <id>"
