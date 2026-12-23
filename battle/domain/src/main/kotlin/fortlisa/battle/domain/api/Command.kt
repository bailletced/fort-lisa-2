package fortlisa.battle.domain.api

/** The only inputs of the engine (CLAUDE.md rule 2). */
sealed interface Command {
    val playerId: Int
}

/** Ignored outside DEPLOY. */
data class StartBattle(override val playerId: Int) : Command
