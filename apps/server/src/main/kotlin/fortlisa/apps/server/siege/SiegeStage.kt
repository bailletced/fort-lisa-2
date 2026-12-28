package fortlisa.apps.server.siege

import fortlisa.apps.server.runner.MatchRunnerListener
import fortlisa.apps.server.runner.SessionPlan
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.def.UnitDef
import net.minestom.server.entity.GameMode
import net.minestom.server.instance.Instance

/** Shows a siege to those who play it: their outfit, their body, what they read and hear. Write-only on the battle. */
class SiegeStage(instance: Instance, private val siegeRoster: SiegeRoster) : MatchRunnerListener {
    private val siegeHud = SiegeHud()
    private val heroBlows = HeroBlows(instance)

    override fun sessionStarted(plan: SessionPlan) {
        val def = plan.resolvedScenario.definition.scenario.siege
        // The commands of a replay are those of its own players: the present ones watch.
        val siege = if (def == null || plan.replay != null) null else LiveSiege(plan, def)
        // An ability without a gesture is refused now, not at its first blow.
        if (siege?.def?.dwelling != null) siege.heroDef.abilities.forEach(HeroHands::clipOf)
        siegeRoster.siege = siege
        val heroPlayers = siegeRoster.heroPlayers.values
        for (heroPlayer in heroPlayers) {
            heroPlayer.forget()
            if (siege != null) HeroOutfit.putOn(heroPlayer.player, siege) else HeroOutfit.takeOff(heroPlayer.player)
        }
        siegeHud.reset(heroPlayers.map { it.player }, siege?.def)
    }

    override fun ticked(output: TickOutput, unitTypes: Map<String, UnitDef>) {
        val siege = siegeRoster.siege ?: return
        val view = output.siege ?: return
        siege.phase = output.phase
        for (hero in view.heroes) {
            val heroPlayer = siegeRoster.heroPlayers.values.firstOrNull { it.playerId == hero.playerId } ?: continue
            HeroBody.follow(heroPlayer, hero, output)
        }
        val heroPlayers = siegeRoster.heroPlayers.values
        // The fallen too: a spectator could not ring the bell.
        if (output.phase == MatchPhase.ENDED) heroPlayers.forEach { it.player.gameMode = GameMode.ADVENTURE }
        if (view.dwelling != null) {
            heroPlayers.forEach { heroPlayer ->
                heroPlayer.hero?.let { HeroHands.show(heroPlayer, it, output, siege.heroDef) }
            }
        }
        heroPlayers.forEach { heroPlayer -> heroPlayer.hero?.let { SkillCooldown.show(heroPlayer, it) } }
        heroBlows.show(output, siege.heroDef, heroPlayers)
        siegeHud.show(output, view, siege.def, heroPlayers)
    }

    override fun announce(chatLine: String) = Unit // ArenaStage writes the chat
}
