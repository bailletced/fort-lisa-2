package fortlisa.apps.server.dwelling

import fortlisa.apps.server.siege.DwellingWords
import fortlisa.apps.server.siege.HeroPlayer
import fortlisa.battle.domain.api.Gift
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.DwellingDef
import net.minestom.server.entity.Player
import net.minestom.server.instance.Instance

/** The gifts offered to each player, written over the altars for them alone: another player has other offers. */
internal class OfferedGifts(
    private val instance: Instance,
    private val arena: ArenaDef,
    private val dwellingDef: DwellingDef,
) {
    private val shown = mutableMapOf<Player, Offer>()

    fun update(heroPlayers: Collection<HeroPlayer>) {
        // Who left takes their offer away.
        shown.keys.filter { player -> heroPlayers.none { it.player === player } }.forEach { remove(it) }
        for (heroPlayer in heroPlayers) {
            val gifts = heroPlayer.hero?.offer.orEmpty()
            val player = heroPlayer.player
            if (gifts == shown[player]?.gifts.orEmpty()) continue
            remove(player)
            if (gifts.isNotEmpty()) {
                shown[player] = Offer(
                    gifts,
                    gifts.mapIndexed { altar, gift -> show(player, altar, gift) },
                )
            }
        }
    }

    fun remove() = shown.keys.toList().forEach(::remove)

    private fun show(player: Player, altar: Int, gift: Gift): Sight =
        Sight.wordsFor(player, instance, arena.standingAt(dwellingDef.altars[altar]), DwellingWords.gift(gift))

    private fun remove(player: Player) {
        shown.remove(player)?.sights?.forEach(Sight::remove)
    }

    private class Offer(val gifts: List<Gift>, val sights: List<Sight>)
}
