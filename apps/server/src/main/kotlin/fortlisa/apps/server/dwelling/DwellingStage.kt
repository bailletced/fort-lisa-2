package fortlisa.apps.server.dwelling

import fortlisa.apps.server.runner.MatchRunnerListener
import fortlisa.apps.server.runner.SessionPlan
import fortlisa.apps.server.siege.SiegeRoster
import fortlisa.battle.domain.api.HandAction
import fortlisa.battle.domain.api.Interacted
import fortlisa.battle.domain.api.MatchEnded
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitSpawned
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.DwellingDef
import fortlisa.battle.domain.def.SiegeDef
import fortlisa.battle.domain.def.UnitDef
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.title.Title
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.instance.Instance
import net.minestom.server.network.packet.server.play.ParticlePacket
import net.minestom.server.particle.Particle

/**
 * Shows a dwelling, played or replayed (engine.md §12): the night, the light and what it lights, what there is to use,
 * the gifts, and the door that opens at the end. Told of a new session before ArenaStage, whose blocks it gives back.
 */
class DwellingStage(private val instance: Instance, private val siegeRoster: SiegeRoster) : MatchRunnerListener {
    private var scene: Scene? = null

    override fun sessionStarted(plan: SessionPlan) {
        scene?.remove()
        val definition = plan.resolvedScenario.definition
        val siege = definition.scenario.siege
        val dwelling = siege?.dwelling
        if (scene != null && dwelling == null) instance.time = DAY
        scene = dwelling?.let { Scene(definition.arena, it) }
    }

    override fun ticked(output: TickOutput, unitTypes: Map<String, UnitDef>) {
        scene?.show(output)
    }

    override fun announce(chatLine: String) = Unit // ArenaStage writes the chat

    private inner class Scene(private val arena: ArenaDef, private val def: DwellingDef) {
        private val sights = DwellingSights(instance, arena, def)
        private val offeredGifts = OfferedGifts(instance, arena, def)
        private val lights = DwellingLights(instance, arena)
        private val nextDoor = NextDoor(instance, arena)
        private val afflictions = Afflictions(instance)
        private val fires = Fires(instance)
        private var hasOffer = false
        private var isAwake = false

        fun remove() {
            sights.remove()
            offeredGifts.remove()
            afflictions.remove()
            lights.remove()
            nextDoor.close()
        }

        fun show(output: TickOutput) {
            val view = output.siege?.dwelling ?: return
            if (output.tick % NIGHT_PERIOD == 0) instance.time = NIGHT
            sights.update(view)
            offeredGifts.update(siegeRoster.heroPlayers.values)
            afflictions.show(output)
            output.units.firstOrNull { it.id == view.lightId }?.let { lights.follow(Pos(it.x, it.y, it.z)) }
            if (view.isLightSet && !isAwake) wake()
            lights.tick()
            output.siege?.let(fires::show)
            output.events.filterIsInstance<Interacted>().forEach { answer(it, output) }
            announceOffer()
            if (output.events.any { it is MatchEnded && it.winner == SiegeDef.DEFENDERS }) nextDoor.open()
        }

        /** The hands did something: a burst of sparks where they are. */
        private fun answer(interacted: Interacted, output: TickOutput) {
            val unit = output.units.firstOrNull { it.id == interacted.unitId } ?: return
            val hands = Vec(unit.x, unit.y + HANDS, unit.z)
            instance.sendGroupedPacket(ParticlePacket(Particle.END_ROD, hands, SPREAD, SPARK_SPEED, SPARKS))
            if (interacted.action == HandAction.RAISE_RUIN) {
                raiseDust(checkNotNull(interacted.subject) { "a ruin has an id" }, output)
            }
        }

        private fun wake() {
            isAwake = true
            val hearth = arena.places.getValue(def.hearth)
            lights.wake(Vec(hearth.x, arena.floorY + 1.0, hearth.z))
            tell("The castle stirs", "${def.shards} shards for ${def.ruins.size} ruins")
        }

        /** Over what the ruin builds, and around who comes with it. */
        private fun raiseDust(ruinId: String, output: TickOutput) {
            val built = def.ruins.first { it.id == ruinId }.terrain.map { (_, cells) -> cells }.map {
                Vec((it.minX + it.maxX + 1) / 2.0, arena.floorY + 2.0, (it.minZ + it.maxZ + 1) / 2.0)
            }
            val newcomerIds = output.events.filterIsInstance<UnitSpawned>().map { it.unitId }
            val newcomers = output.units.filter { it.id in newcomerIds }.map { Vec(it.x, it.y + HANDS, it.z) }
            for (at in built + newcomers) {
                instance.sendGroupedPacket(ParticlePacket(Particle.POOF, at, DUST_SPREAD, SPARK_SPEED, DUST))
            }
        }

        private fun announceOffer() {
            val isOffered = siegeRoster.heroPlayers.values.any { it.hero?.offer.orEmpty().isNotEmpty() }
            if (isOffered && !hasOffer) {
                tell("Two gifts are offered", "On the altars, near the hearth")
            }
            hasOffer = isOffered
        }

        private fun tell(title: String, subtitle: String) {
            val shown = Title.title(Component.text(title, NamedTextColor.GOLD), Component.text(subtitle))
            siegeRoster.heroPlayers.keys.forEach { it.showTitle(shown) }
        }
    }

    private companion object {
        /** Minecraft's hours: midnight, held against its clock, and the morning. */
        const val NIGHT = 18_000L
        const val DAY = 1_000L
        const val NIGHT_PERIOD = 100
        const val SPARKS = 24
        const val SPARK_SPEED = 0.08f
        const val DUST = 60

        // Blocks.
        const val HANDS = 1.3
        val SPREAD = Vec(0.4, 0.4, 0.4)
        val DUST_SPREAD = Vec(1.0, 1.4, 1.6)
    }
}
