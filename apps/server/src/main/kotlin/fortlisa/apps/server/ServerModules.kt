package fortlisa.apps.server

import fortlisa.apps.server.command.BattleCommand
import fortlisa.apps.server.command.DebugCommand
import fortlisa.apps.server.command.ReplayCommand
import fortlisa.apps.server.command.ScenarioCommand
import fortlisa.apps.server.command.TraceCommand
import fortlisa.apps.server.debug.NavDebugOverlay
import fortlisa.apps.server.dwelling.CarriedLightRenderer
import fortlisa.apps.server.dwelling.DwellingStage
import fortlisa.apps.server.render.FallbackRenderer
import fortlisa.apps.server.render.HealthGaugeRenderer
import fortlisa.apps.server.render.LayeredUnitRenderer
import fortlisa.apps.server.render.PlaceholderProjectileRenderer
import fortlisa.apps.server.render.PlaceholderRenderer
import fortlisa.apps.server.render.RenderDriver
import fortlisa.apps.server.render.WoundRenderer
import fortlisa.apps.server.render.wsee.WseeRenderer
import fortlisa.apps.server.runner.JsonlTraceFiles
import fortlisa.apps.server.runner.MatchRunner
import fortlisa.apps.server.runner.MatchRunnerListeners
import fortlisa.apps.server.runner.TraceFiles
import fortlisa.apps.server.siege.PlayedHeroRenderer
import fortlisa.apps.server.siege.SiegeControls
import fortlisa.apps.server.siege.SiegeRoster
import fortlisa.apps.server.siege.SiegeStage
import fortlisa.battle.application.reader.ContentCatalog
import fortlisa.battle.application.reader.ReplayReader
import fortlisa.battle.infra.content.YamlContentCatalog
import fortlisa.battle.infra.trace.JsonReplayReader
import net.minestom.server.ServerProcess
import net.minestom.server.instance.InstanceContainer
import net.minestom.server.instance.LightingChunk
import org.koin.core.module.Module
import org.koin.core.qualifier.Qualifier
import org.koin.core.qualifier.named
import org.koin.dsl.module
import java.nio.file.Path
import java.time.Clock
import kotlin.io.path.isRegularFile

// Koin keys definitions by class: a String and a function type cannot be told apart without a qualifier.

/** Qualifies the engine version string recorded in traces and replays (docs/data-formats.md §Empreintes). */
internal val ENGINE_VERSION_QUALIFIER: Qualifier = named("engineVersion")

/** Qualifies the `(String) -> Boolean` telling whether a model name has a converted model (the renderers' choice). */
internal val HAS_MODEL_QUALIFIER: Qualifier = named("hasModel")

/** The model every projectile is shown with: J1 has one projectile, the archer's arrow (engine.md §6.2). */
internal const val PROJECTILE_MODEL = "arrow"

/**
 * The game on a Minestom process (architecture.md §Serveur, ADR 0022): the instance holding the arena, the renderers
 * driven by RenderDriver, the MatchRunner, the player commands and the FortLisaServer that schedules them. It needs
 * a ServerProcess, a ContentCatalog, a ReplayReader, TraceFiles, the engine version ([ENGINE_VERSION_QUALIFIER])
 * and `hasModel` ([HAS_MODEL_QUALIFIER]): [localServerModule] gives those of `make server`, the tests give theirs.
 * A function, not a `val`: a Koin module keeps the instances of its `single`s, so a shared one would hand the
 * MatchRunner of one server to the next.
 */
internal fun serverModule(): Module = module {
    single { get<ServerProcess>().instance().createInstanceContainer().apply { setChunkSupplier(::LightingChunk) } }
    single { WseeRenderer(get<InstanceContainer>(), PROJECTILE_MODEL) }
    single { NavDebugOverlay(get<InstanceContainer>()) }
    single { ArenaStage(get<InstanceContainer>(), get()) }
    single { SiegeRoster() }
    single { DwellingStage(get<InstanceContainer>(), get()) }
    single { SiegeStage(get<InstanceContainer>(), get()) }
    single { SiegeControls(get(), get()) }
    single { ServerPlayers(get(), get()) }
    single {
        val hasModel = get<(String) -> Boolean>(HAS_MODEL_QUALIFIER)
        val instance = get<InstanceContainer>()
        val placeholderRenderer = PlaceholderRenderer(instance)
        val fallbackRenderer =
            FallbackRenderer(get<WseeRenderer>(), placeholderRenderer) { unitDef -> hasModel(unitDef.model) }
        val unitRenderer =
            LayeredUnitRenderer(listOf(fallbackRenderer, WoundRenderer(instance), HealthGaugeRenderer(instance)))
        val playedHeroRenderer = PlayedHeroRenderer(CarriedLightRenderer(unitRenderer, get()), get())
        // Like the units: the arrow model when it was converted, else the placeholder (CLAUDE.md rule 7).
        val projectileRenderer = if (hasModel(PROJECTILE_MODEL)) {
            get<WseeRenderer>().projectiles
        } else {
            PlaceholderProjectileRenderer(instance)
        }
        val renderDriver = RenderDriver(playedHeroRenderer, projectileRenderer)
        val listeners = MatchRunnerListeners(listOf(get<DwellingStage>(), get<ArenaStage>(), get<SiegeStage>()))
        MatchRunner(renderDriver, get(ENGINE_VERSION_QUALIFIER), get(), listeners)
    }

    single {
        val matchRunner = get<MatchRunner>()
        val commands = listOf(
            ScenarioCommand(get(), matchRunner),
            BattleCommand(matchRunner),
            ReplayCommand(get(), get(), matchRunner, get(ENGINE_VERSION_QUALIFIER)),
            TraceCommand(matchRunner),
            DebugCommand(get()),
        )
        FortLisaServer(
            process = get(),
            instance = get(),
            matchRunner = matchRunner,
            serverPlayers = get(),
            arenaStage = get(),
            commands = commands,
        )
    }
}

/**
 * The adapters of the local server (docs/tooling.md §Serveur): [process] (`MinecraftServer.process()` in `main`, the
 * process of an `Env` in ServerModulesTest), the content of [dataRoot], the replay files, the trace files of
 * `run/traces/` stamped by the system clock, and the models of [modelsDir].
 */
internal fun localServerModule(process: ServerProcess, dataRoot: Path, modelsDir: Path, engineVersion: String): Module =
    module {
        single { process }
        single<ContentCatalog> { YamlContentCatalog(dataRoot) }
        single<ReplayReader> { JsonReplayReader() }
        single<TraceFiles> { JsonlTraceFiles(Path.of("run", "traces"), Clock.systemDefaultZone()) }
        single(ENGINE_VERSION_QUALIFIER) { engineVersion }
        single<(String) -> Boolean>(HAS_MODEL_QUALIFIER) {
            { model -> modelsDir.resolve("$model.bbmodel").isRegularFile() }
        }
    }
