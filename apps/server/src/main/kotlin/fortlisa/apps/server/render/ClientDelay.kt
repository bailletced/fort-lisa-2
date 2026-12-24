package fortlisa.apps.server.render

/**
 * How late, in ticks, a client shows a WSEE model where the engine puts it: it glides the root, an armor stand, over
 * 3 ticks (the bones, over 2). What a client shows at once, a particle or the length of a gauge, waits as long:
 * otherwise a blow would hurt before the blade, or the charging horse, is seen reaching its target.
 */
internal const val CLIENT_DELAY_TICKS = 3
