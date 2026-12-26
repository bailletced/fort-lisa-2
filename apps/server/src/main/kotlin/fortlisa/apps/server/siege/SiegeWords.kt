package fortlisa.apps.server.siege

/** How a siege names what is defended, and its two ends. */
internal data class SiegeWords(val banner: String, val won: String, val lost: String) {
    companion object {
        val KEEP = SiegeWords("The banner", won = "The castle holds", lost = "The banner has fallen")
        val DWELLING = SiegeWords("The pillar of fire", won = "The next door opens", lost = "The fire is out")
    }
}
