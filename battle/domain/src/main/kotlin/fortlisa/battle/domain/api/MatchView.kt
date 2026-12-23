package fortlisa.battle.domain.api

/** Read-only view of a match: what the application layer and the apps see. */
interface MatchView {
    /** -1 before the first step(). */
    val tick: Int
    val phase: MatchPhase

    /** Tick at which StartBattle was applied. */
    val battleStartTick: Int?

    /** 0 before the first step(). */
    val stateHash: Long

    /** world.result after the last step(). */
    val result: MatchResult?
}
