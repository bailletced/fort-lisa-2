package fortlisa.apps.server.command

import fortlisa.apps.server.chat.ChatLines
import fortlisa.apps.server.runner.MatchRunner
import fortlisa.battle.domain.api.StartBattle
import net.minestom.server.command.builder.Command
import net.minestom.server.command.builder.arguments.ArgumentType

/**
 * `/battle start` drops StartBattle(0) in the queue, refused while a replay plays its own commands; `/battle reset`
 * asks for a new session with the same definition and seed (architecture.md §Serveur; J1 has one player, id 0).
 */
class BattleCommand(matchRunner: MatchRunner) : Command("battle") {
    init {
        setDefaultExecutor { sender, _ -> sender.sendMessage(ChatLines.USAGE_BATTLE) }
        addSyntax({ sender, _ ->
            val plan = matchRunner.currentPlan ?: return@addSyntax sender.sendMessage(ChatLines.NO_SCENARIO)
            if (plan.replay != null) return@addSyntax sender.sendMessage(ChatLines.START_DURING_REPLAY)
            matchRunner.submit(StartBattle(PLAYER_ID))
            sender.sendMessage(ChatLines.BATTLE_STARTING)
        }, ArgumentType.Literal("start"))
        addSyntax({ sender, _ ->
            val plan = matchRunner.currentPlan ?: return@addSyntax sender.sendMessage(ChatLines.NO_SCENARIO)
            matchRunner.replaceSession(plan.reset())
            sender.sendMessage(ChatLines.resetting(plan.scenarioId))
        }, ArgumentType.Literal("reset"))
    }

    private companion object {
        const val PLAYER_ID = 0
    }
}
