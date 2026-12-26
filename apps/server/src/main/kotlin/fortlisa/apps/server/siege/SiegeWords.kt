package fortlisa.apps.server.siege

/** How a siege names what is defended, the skill of its hero, and its two ends. */
internal data class SiegeWords(val banner: String, val skill: String, val won: String, val lost: String) {
    companion object {
        val KEEP = SiegeWords("The banner", "Shockwave", won = "The castle holds", lost = "The banner has fallen")
        val DWELLING = SiegeWords("The fire", "Wave of fire", won = "The next door opens", lost = "The fire is out")
    }
}
