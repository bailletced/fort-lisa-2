package fortlisa.apps.server.siege

import fortlisa.apps.server.dwelling.DwellingWords
import fortlisa.battle.domain.api.HeroView
import fortlisa.battle.domain.api.MatchEnded
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.SiegeView
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.def.SiegeDef
import fortlisa.battle.domain.tuning.Tuning
import net.kyori.adventure.bossbar.BossBar
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.title.Title
import net.minestom.server.entity.Player
import net.minestom.server.sound.SoundEvent

/**
 * What the players of a siege read: the banner on top, the wave and their hero above the hotbar, a title for each wave
 * and for the end.
 */
internal class SiegeHud {
    private val bannerBar = BossBar.bossBar(
        Component.empty(),
        BossBar.MAX_PROGRESS,
        BossBar.Color.BLUE,
        BossBar.Overlay.NOTCHED_10,
    )
    private var wave = 0
    private var siegeWords = SiegeWords.KEEP

    /** Null without a siege to play. */
    fun reset(players: Collection<Player>, siegeDef: SiegeDef?) {
        wave = 0
        siegeWords = if (siegeDef?.dwelling == null) SiegeWords.KEEP else SiegeWords.DWELLING
        bannerBar.name(Component.text(siegeWords.banner))
        bannerBar.progress(BossBar.MAX_PROGRESS)
        if (siegeDef != null) {
            players.forEach { it.showBossBar(bannerBar) }
        } else {
            players.forEach {
                it.hideBossBar(
                    bannerBar,
                )
            }
        }
    }

    fun show(output: TickOutput, siegeView: SiegeView, siegeDef: SiegeDef, heroPlayers: Collection<HeroPlayer>) {
        if (siegeView.wave > wave) announceWave(siegeView, heroPlayers)
        wave = siegeView.wave
        output.events.filterIsInstance<MatchEnded>().forEach { announceEnd(it, heroPlayers) }
        updateBannerBar(output, siegeDef)
        if (output.tick % REFRESH_TICKS == 0) refreshLines(output, siegeView, heroPlayers)
    }

    private fun updateBannerBar(output: TickOutput, siegeDef: SiegeDef) {
        val banner = output.units.firstOrNull { it.type == siegeDef.banner }
        val left = if (banner == null) 0.0 else banner.hp / banner.maxHp
        bannerBar.progress(left.toFloat().coerceAtLeast(0f))
    }

    private fun refreshLines(output: TickOutput, siegeView: SiegeView, heroPlayers: Collection<HeroPlayer>) {
        val enemies = output.units.count { it.team == SiegeDef.ATTACKERS && it.hp > 0.0 }
        for (heroPlayer in heroPlayers) {
            val hero = heroPlayer.hero ?: continue
            // Again at each refresh, for who arrives during the battle: showing a bar twice changes nothing.
            heroPlayer.player.showBossBar(bannerBar)
            val line = when (output.phase) {
                MatchPhase.DEPLOY -> Component.text("Ring the bell (key 9, right click) to start")
                else -> battleLine(siegeView, hero, enemies)
            }
            heroPlayer.player.sendActionBar(line)
        }
    }

    /** What the hands could do comes first: it is what the player stopped for. */
    private fun battleLine(siegeView: SiegeView, hero: HeroView, enemies: Int): Component {
        val dwelling = siegeView.dwelling
        val prompt = dwelling?.let { view -> hero.atHand?.let { DwellingWords.prompt(it, view) } }
        if (prompt != null) return prompt
        val aim = dwelling?.let { DwellingWords.objective(hero, it) } ?: waveLine(siegeView, enemies)
        return Component.text("$aim  |  ${heroLine(siegeView, hero)}")
    }

    private fun waveLine(siegeView: SiegeView, enemies: Int): String {
        val rest = siegeView.restTicks ?: return "Wave ${siegeView.wave}/${siegeView.waveCount}: $enemies enemies"
        return "Wave ${siegeView.wave + 1}/${siegeView.waveCount} in ${seconds(rest)} s"
    }

    private fun heroLine(siegeView: SiegeView, hero: HeroView): String {
        if (hero.unitId == null) return "You are back in ${seconds(hero.respawnTicks)} s"
        val cooldown = hero.cooldowns[HeroAbilities.SHOCKWAVE]
        val shockwave = if (cooldown == 0) "ready" else "${seconds(cooldown)} s"
        val first = siegeView.dwelling?.let { "Shards: ${it.shards}" }
            ?: "Army: ${siegeView.order?.name?.lowercase() ?: "no order"}"
        return "$first  |  Shockwave: $shockwave"
    }

    private fun announceWave(siegeView: SiegeView, heroPlayers: Collection<HeroPlayer>) {
        val isLast = siegeView.wave == siegeView.waveCount
        val name = if (isLast) "Last wave" else "Wave ${siegeView.wave} of ${siegeView.waveCount}"
        val title = Title.title(Component.text(name, NamedTextColor.RED), Component.text("They come from the west"))
        val horn = Sound.sound(SoundEvent.EVENT_RAID_HORN, Sound.Source.MASTER, HORN_VOLUME, 1f)
        for (heroPlayer in heroPlayers) {
            heroPlayer.player.showTitle(title)
            heroPlayer.player.playSound(horn)
        }
    }

    private fun announceEnd(end: MatchEnded, heroPlayers: Collection<HeroPlayer>) {
        val hasWon = end.winner == SiegeDef.DEFENDERS
        val outcome = when {
            hasWon -> Component.text(siegeWords.won, NamedTextColor.GOLD)
            end.winner == null -> Component.text("Night falls", NamedTextColor.GRAY)
            else -> Component.text(siegeWords.lost, NamedTextColor.RED)
        }
        val event = if (hasWon) SoundEvent.UI_TOAST_CHALLENGE_COMPLETE else SoundEvent.ENTITY_WITHER_SPAWN
        val sound = Sound.sound(event, Sound.Source.MASTER, 1f, 1f)
        for (heroPlayer in heroPlayers) {
            heroPlayer.player.showTitle(Title.title(outcome, Component.empty()))
            heroPlayer.player.playSound(sound)
        }
    }

    /** Rounded up: "0 s" would be over already. */
    private fun seconds(ticks: Int): Int = (ticks + Tuning.TICKS_PER_SECOND - 1) / Tuning.TICKS_PER_SECOND

    private companion object {
        const val REFRESH_TICKS = 4

        /** Above 1: heard from further away, not louder. */
        const val HORN_VOLUME = 4f
    }
}
