package fortlisa.apps.server

import fortlisa.apps.server.render.wsee.WseeRenderer
import fortlisa.apps.server.siege.SiegeControls
import net.minestom.server.entity.GameMode
import net.minestom.server.entity.Player
import net.minestom.server.event.Event
import net.minestom.server.event.EventNode
import net.minestom.server.event.player.PlayerDisconnectEvent
import net.minestom.server.event.player.PlayerSpawnEvent
import java.util.concurrent.ConcurrentLinkedQueue

/** The players of the server, for the tick task: who arrives, who leaves, and what they do in a siege. */
class ServerPlayers(
    /** WSEE bones are not auto-viewable: each arriving player is registered with it, each leaving one removed. */
    private val wseeRenderer: WseeRenderer,
    private val siegeControls: SiegeControls,
) {
    /** The listeners leave these for the tick task: WseeRenderer is not thread-safe (ADR 0015), nor is a siege. */
    private val viewerRequests = ConcurrentLinkedQueue<ViewerRequest>()

    fun listenTo(events: EventNode<Event>) {
        siegeControls.listenTo(events)
        events.addListener(PlayerSpawnEvent::class.java) { event ->
            event.player.gameMode = GameMode.CREATIVE
            event.player.isFlying = true
            if (event.isFirstSpawn) viewerRequests.add(ViewerRequest(event.player, joined = true))
        }
        events.addListener(PlayerDisconnectEvent::class.java) { event ->
            viewerRequests.add(ViewerRequest(event.player, joined = false))
        }
    }

    /** Before the session steps. */
    fun tick() {
        while (true) {
            val request = viewerRequests.poll() ?: break
            if (request.joined) welcome(request.player) else dismiss(request.player)
        }
        siegeControls.collect()
    }

    private fun welcome(player: Player) {
        wseeRenderer.addViewer(player)
        siegeControls.welcome(player)
    }

    private fun dismiss(player: Player) {
        wseeRenderer.removeViewer(player)
        siegeControls.dismiss(player)
    }

    private class ViewerRequest(val player: Player, val joined: Boolean)
}
