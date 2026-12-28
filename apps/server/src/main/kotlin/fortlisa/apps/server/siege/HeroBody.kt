package fortlisa.apps.server.siege

import fortlisa.battle.domain.api.HeroView
import fortlisa.battle.domain.api.KnockedBack
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.tuning.Tuning
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.GameMode
import net.minestom.server.entity.RelativeFlags
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Keeps the body of a player on their hero, which the engine alone moves (CLAUDE.md rule 1). The player walks freely,
 * ahead of the hero that follows; they are brought back when something holds it, such as a crowd.
 */
internal object HeroBody {
    fun follow(heroPlayer: HeroPlayer, hero: HeroView, output: TickOutput) {
        val unitId = hero.unitId
        val before = heroPlayer.hero?.unitId
        heroPlayer.hero = hero
        val unit = unitId?.let { id -> output.units.firstOrNull { it.id == id } }
        when {
            unit == null -> if (before != null) heroPlayer.player.gameMode = GameMode.SPECTATOR
            unitId != before -> appear(heroPlayer, unit)
            else -> stayTogether(heroPlayer, unit, output)
        }
    }

    private fun appear(heroPlayer: HeroPlayer, unit: UnitView) {
        heroPlayer.player.gameMode = GameMode.ADVENTURE
        heroPlayer.player.health = HeroOutfit.MAX_HEALTH
        heroPlayer.lastMove = null
        bringBack(heroPlayer, unit)
    }

    private fun stayTogether(heroPlayer: HeroPlayer, unit: UnitView, output: TickOutput) {
        val player = heroPlayer.player
        // Never 0: the player would die for Minecraft, while the engine decides who falls.
        val health = (unit.hp / unit.maxHp * HeroOutfit.MAX_HEALTH).toFloat().coerceAtLeast(LAST_HEART)
        if (abs(player.health - health) > HEALTH_STEP) player.health = health
        output.events.filterIsInstance<KnockedBack>()
            .filter { it.unitId == unit.id }
            .forEach { throwPlayer(heroPlayer, it) }

        val position = player.position
        val isApart = hypot(position.x() - unit.x, position.z() - unit.z) > APART || abs(position.y() - unit.y) > APART
        val isThrown = unit.state == UnitStateKind.KNOCKED_BACK
        heroPlayer.ticksApart = if (isApart && !isThrown) heroPlayer.ticksApart + 1 else 0
        if (heroPlayer.ticksApart >= APART_TICKS) bringBack(heroPlayer, unit)
    }

    /** The client moves its own player: it is told to go the way the engine throws the hero. */
    private fun throwPlayer(heroPlayer: HeroPlayer, knockback: KnockedBack) {
        val speed = knockback.distance / knockback.ticks * Tuning.TICKS_PER_SECOND
        heroPlayer.player.velocity = Vec(knockback.dirX * speed, LIFT, knockback.dirZ * speed)
    }

    /** Without turning their head. */
    private fun bringBack(heroPlayer: HeroPlayer, unit: UnitView) {
        heroPlayer.ticksApart = 0
        heroPlayer.player.teleport(Pos(unit.x, unit.y, unit.z), null, RelativeFlags.VIEW)
    }

    private const val LAST_HEART = 1f
    private const val HEALTH_STEP = 0.1f

    /** Blocks: beyond, player and hero are no longer together; it covers the lead of a sprinting player with a lag. */
    private const val APART = 3.0

    /** A crowd that holds the hero for a moment, or a jump, must not pull the player back. */
    private const val APART_TICKS = 10

    /** Blocks per second, upwards. */
    private const val LIFT = 5.0
}
