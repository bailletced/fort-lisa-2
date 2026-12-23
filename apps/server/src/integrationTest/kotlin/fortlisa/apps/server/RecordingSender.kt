package fortlisa.apps.server

import net.minestom.server.command.ConsoleSender

/** Fake command sender: keeps the lines the server answers, in order. */
internal class RecordingSender : ConsoleSender() {
    val messages = mutableListOf<String>()

    override fun sendMessage(message: String) {
        messages += message
    }
}
