package fortlisa.apps.server.siege

import fortlisa.battle.domain.api.ArmyOrder
import fortlisa.battle.domain.api.HeroView
import fortlisa.battle.domain.api.MatchEnded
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

/** What the players of a siege read: the banner on top, the wave and their hero above the hotbar, titles at a turn. */
internal class SiegeHud {
    private val bannerBar = BossBar.bossBar(
        Component.text("The banner"),
        BossBar.MAX_PROGRESS,
        BossBar.Color.BLUE,
        BossBar.Overlay.NOTCHED_10,
    )
    private var wave = 0

    fun reset(players: Collection<Player>, isShown: Boolean) {
        wave = 0
        bannerBar.progress(BossBar.MAX_PROGRESS)
        if (isShown) players.forEach { it.showBossBar(bannerBar) } else players.forEach { it.hideBossBar(bannerBar) }
    }

    fun show(output: TickOutput, view: SiegeView, siege: SiegeDef, heroPlayers: Collection<HeroPlayer>) {
        val banner = output.units.firstOrNull { it.type == siege.banner }
        bannerBar.progress(((banner?.hp ?: 0.0) / (banner?.maxHp ?: 1.0)).toFloat().coerceIn(0f, BossBar.MAX_PROGRESS))
        if (view.wave > wave) announceWave(view, heroPlayers)
        wave = view.wave
        output.events.filterIsInstance<MatchEnded>().forEach { announceEnd(it, heroPlayers) }
        if (output.tick % REFRESH_TICKS != 0) return
        val enemies = output.units.count { it.team == SiegeDef.ATTACKERS && it.hp > 0.0 }
        for (heroPlayer in heroPlayers) {
            val hero = heroPlayer.hero ?: continue
            // Again at each refresh, for who arrives during the battle: showing a bar twice changes nothing.
            heroPlayer.player.showBossBar(bannerBar)
            val line = "${waveLine(view, enemies)}  |  ${heroLine(view.order, hero)}"
            heroPlayer.player.sendActionBar(Component.text(line))
        }
    }

    private fun waveLine(view: SiegeView, enemies: Int): String {
        val rest = view.restTicks ?: return "Wave ${view.wave}/${view.waveCount}: $enemies enemies"
        return "Wave ${view.wave + 1}/${view.waveCount} in ${seconds(rest)} s"
    }

    private fun heroLine(order: ArmyOrder?, hero: HeroView): String {
        if (hero.unitId == null) return "You are back in ${seconds(hero.respawnTicks)} s"
        val skill = hero.cooldowns.getOrNull(1) ?: 0
        val shockwave = if (skill == 0) "ready" else "${seconds(skill)} s"
        return "Army: ${order?.name?.lowercase() ?: "no order"}  |  Shockwave: $shockwave"
    }

    private fun announceWave(view: SiegeView, heroPlayers: Collection<HeroPlayer>) {
        val name = if (view.wave == view.waveCount) "Last wave" else "Wave ${view.wave} of ${view.waveCount}"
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
            hasWon -> Component.text("The castle holds", NamedTextColor.GOLD)
            end.winner == null -> Component.text("Night falls", NamedTextColor.GRAY)
            else -> Component.text("The banner has fallen", NamedTextColor.RED)
        }
        val event = if (hasWon) SoundEvent.UI_TOAST_CHALLENGE_COMPLETE else SoundEvent.ENTITY_WITHER_SPAWN
        val sound = Sound.sound(event, Sound.Source.MASTER, 1f, 1f)
        for (heroPlayer in heroPlayers) {
            heroPlayer.player.showTitle(Title.title(outcome, Component.text("Ring the bell (key 9) to play again")))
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
