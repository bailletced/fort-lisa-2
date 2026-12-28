package fortlisa.apps.server.siege

import fortlisa.apps.server.render.engineYaw
import fortlisa.apps.server.runner.MatchRunner
import fortlisa.battle.domain.api.ArmyOrder
import fortlisa.battle.domain.api.Command
import fortlisa.battle.domain.api.HeroStrike
import fortlisa.battle.domain.api.Interact
import fortlisa.battle.domain.api.JoinSiege
import fortlisa.battle.domain.api.LeaveSiege
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.MoveHero
import fortlisa.battle.domain.api.OrderArmy
import fortlisa.battle.domain.api.StartBattle
import net.minestom.server.entity.GameMode
import net.minestom.server.entity.Player
import net.minestom.server.entity.PlayerHand
import net.minestom.server.event.Event
import net.minestom.server.event.EventNode
import net.minestom.server.event.item.ItemDropEvent
import net.minestom.server.event.player.PlayerChangeHeldSlotEvent
import net.minestom.server.event.player.PlayerHandAnimationEvent
import net.minestom.server.event.player.PlayerSwapItemEvent
import net.minestom.server.event.player.PlayerUseItemEvent
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * What the players of a siege do, turned into commands (engine.md §11): nothing they do changes the battle otherwise.
 * The listeners run on Minestom's threads and only leave a gesture; [collect] reads them in the tick task.
 */
class SiegeControls(private val matchRunner: MatchRunner, private val siegeRoster: SiegeRoster) {
    private val gestures = ConcurrentLinkedQueue<PlayerGesture>()

    /** Since the server started. */
    private val startedScenarioIds = mutableSetOf<String>()

    fun listenTo(events: EventNode<Event>) {
        events.addListener(PlayerHandAnimationEvent::class.java) { event ->
            if (event.hand == PlayerHand.MAIN) leave(event.player, Gesture.STRIKE)
        }
        events.addListener(PlayerUseItemEvent::class.java) { event ->
            val gesture = if (event.player.holdsTheBell) Gesture.RING else Gesture.SKILL
            if (event.hand == PlayerHand.MAIN) leave(event.player, gesture)
        }
        events.addListener(PlayerSwapItemEvent::class.java) { event ->
            if (event.player.isInASiege) event.isCancelled = true
            leave(event.player, Gesture.SWAP)
        }
        events.addListener(PlayerChangeHeldSlotEvent::class.java) { event ->
            val order = ORDER_SLOTS[event.newSlot.toInt()]
            if (order == null || !event.player.isInASiege) return@addListener
            event.isCancelled = true // Minestom puts them back on the slot they held
            leave(event.player, order)
        }
        events.addListener(ItemDropEvent::class.java) { event ->
            if (event.player.isInASiege) event.isCancelled = true
        }
    }

    private fun leave(player: Player, gesture: Gesture) {
        if (player.isInASiege) gestures.add(PlayerGesture(player, gesture))
    }

    fun welcome(player: Player) {
        siegeRoster.admit(player)
        siegeRoster.siege?.let { HeroOutfit.putOn(player, it) }
    }

    fun dismiss(player: Player) {
        val heroPlayer = siegeRoster.heroPlayers.remove(player) ?: return
        val siege = siegeRoster.siege ?: return
        if (heroPlayer.hasJoined && isOpen(siege)) matchRunner.submit(LeaveSiege(heroPlayer.playerId), siege.plan)
    }

    /** Before the session steps. */
    fun collect() {
        val siege = siegeRoster.siege ?: return gestures.clear()
        if (isOpen(siege)) {
            for (heroPlayer in siegeRoster.heroPlayers.values) {
                if (!heroPlayer.hasJoined) matchRunner.submit(JoinSiege(heroPlayer.playerId), siege.plan)
                heroPlayer.hasJoined = true
                // Before the gestures: a blow goes where the player looks now.
                move(siege, heroPlayer)
            }
        }
        while (isCurrent(siege)) {
            val (player, gesture) = gestures.poll() ?: break
            siegeRoster.heroPlayers[player]?.let { answer(siege, it, gesture) }
        }
    }

    private fun answer(siege: LiveSiege, heroPlayer: HeroPlayer, gesture: Gesture) {
        if (gesture == Gesture.RING) return ring(siege, heroPlayer.playerId)
        if (isOpen(siege)) commandOf(gesture, heroPlayer)?.let { matchRunner.submit(it, siege.plan) }
    }

    /** False once another session was asked for: the gestures left are for that one. */
    private fun isCurrent(siege: LiveSiege): Boolean = matchRunner.currentPlan === siege.plan

    /** After the end, nothing more enters the session: its replay would record it. */
    private fun isOpen(siege: LiveSiege): Boolean = isCurrent(siege) && siege.phase != MatchPhase.ENDED

    private fun move(siege: LiveSiege, heroPlayer: HeroPlayer) {
        val player = heroPlayer.player
        if (heroPlayer.hero?.unitId == null || player.gameMode != GameMode.ADVENTURE) return
        val position = player.position
        val move = MoveHero(
            heroPlayer.playerId,
            x = position.x(),
            z = position.z(),
            elevation = position.y() - (siege.arena.floorY + 1),
            yaw = engineYaw(position.yaw()),
        )
        if (move == heroPlayer.lastMove) return
        heroPlayer.lastMove = move
        matchRunner.submit(move, siege.plan)
    }

    private fun commandOf(gesture: Gesture, heroPlayer: HeroPlayer): Command? {
        val playerId = heroPlayer.playerId
        return when (gesture) {
            Gesture.STRIKE -> HeroStrike(playerId, HeroStrike.BLOW)

            // The hands come first (engine.md §12); with nothing they can do, F spares a trackpad its right click.
            Gesture.SWAP if heroPlayer.hero?.atHand?.isReady == true -> Interact(playerId)

            Gesture.SKILL, Gesture.SWAP -> HeroStrike(playerId, HeroStrike.SKILL)

            Gesture.RALLY -> OrderArmy(playerId, ArmyOrder.RALLY)

            Gesture.STAND -> OrderArmy(playerId, ArmyOrder.STAND)

            Gesture.ASSAULT -> OrderArmy(playerId, ArmyOrder.ASSAULT)

            Gesture.RING -> null
        }
    }

    /** One gesture to play, and to play again. During the battle it does nothing: `/battle reset` gives up. */
    private fun ring(siege: LiveSiege, playerId: Int) {
        if (siege.phase == MatchPhase.BATTLE) return
        val isAgain = !startedScenarioIds.add(siege.plan.scenarioId)
        // Whether players play again unprompted is what the prototype is for (ADR 0031).
        logger.info("siege started by player {}{}", playerId, if (isAgain) ", again" else "")
        val plan = if (siege.phase == MatchPhase.ENDED) siege.plan.again() else siege.plan
        // The bell in hand, a right click would ring instead of striking.
        siegeRoster.heroPlayers.keys.forEach { it.setHeldItemSlot(HeroOutfit.SWORD_SLOT.toByte()) }
        if (plan !== siege.plan) matchRunner.replaceSession(plan)
        matchRunner.submit(StartBattle(playerId), plan)
    }

    private data class PlayerGesture(val player: Player, val gesture: Gesture)

    private enum class Gesture { STRIKE, SKILL, SWAP, RING, RALLY, STAND, ASSAULT }

    private companion object {
        val logger: Logger = LoggerFactory.getLogger(SiegeControls::class.java)

        val ORDER_SLOTS = mapOf(
            HeroOutfit.RALLY_SLOT to Gesture.RALLY,
            HeroOutfit.STAND_SLOT to Gesture.STAND,
            HeroOutfit.ASSAULT_SLOT to Gesture.ASSAULT,
        )
    }
}
