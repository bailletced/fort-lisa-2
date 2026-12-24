package fortlisa.apps.server

import fortlisa.apps.server.command.BattleCommand
import fortlisa.apps.server.command.DebugCommand
import fortlisa.apps.server.command.ReplayCommand
import fortlisa.apps.server.command.ScenarioCommand
import fortlisa.apps.server.command.TraceCommand
import fortlisa.apps.server.debug.NavDebugOverlay
import fortlisa.apps.server.render.FallbackRenderer
import fortlisa.apps.server.render.PlaceholderRenderer
import fortlisa.apps.server.render.RenderDriver
import fortlisa.apps.server.render.UnitRenderer
import fortlisa.apps.server.render.wsee.WseeRenderer
import fortlisa.apps.server.runner.JsonlTraceFiles
import fortlisa.apps.server.runner.MatchRunner
import fortlisa.apps.server.runner.TraceFiles
import fortlisa.battle.application.reader.ContentCatalog
import fortlisa.battle.application.reader.ReplayReader
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.infra.content.YamlContentCatalog
import fortlisa.battle.infra.trace.JsonReplayReader
import net.minestom.server.MinecraftServer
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

/** Qualifies the engine version string recorded in traces and replays (docs/data-formats.md §Empreintes). */
internal val ENGINE_VERSION_QUALIFIER: Qualifier = named("engineVersion")

/** Qualifies the `(UnitDef) -> Boolean` telling whether a unit type has a converted model (FallbackRenderer). */
internal val HAS_MODEL_QUALIFIER: Qualifier = named("hasModel")

/** The directory ModelValidator (battle:infra-content) checks the models in. */
internal val MODELS_DIR: Path = Path.of("assets", "models")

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
    single { WseeRenderer(get<InstanceContainer>()) }
    single { NavDebugOverlay(get<InstanceContainer>()) }
    single { ArenaStage(get<InstanceContainer>(), get()) }
    single<UnitRenderer> {
        FallbackRenderer(get<WseeRenderer>(), PlaceholderRenderer(get<InstanceContainer>()), get(HAS_MODEL_QUALIFIER))
    }
    single { MatchRunner(RenderDriver(get()), get(ENGINE_VERSION_QUALIFIER), get(), get<ArenaStage>()) }

    single { ScenarioCommand(get(), get()) }
    single { BattleCommand(get()) }
    single { ReplayCommand(get(), get(), get(), get(ENGINE_VERSION_QUALIFIER)) }
    single { TraceCommand(get()) }
    single { DebugCommand(get()) }
    single {
        val commands = listOf(
            get<ScenarioCommand>(),
            get<BattleCommand>(),
            get<ReplayCommand>(),
            get<TraceCommand>(),
            get<DebugCommand>(),
        )
        FortLisaServer(
            process = get(),
            instance = get(),
            matchRunner = get(),
            wseeRenderer = get(),
            arenaStage = get(),
            commands = commands,
        )
    }
}

/**
 * The adapters of the local server (docs/tooling.md §Serveur): the process of `MinecraftServer.init`, the content
 * of [dataRoot], the replay files, the trace files of `run/traces/` stamped by the system clock, and the models of
 * [MODELS_DIR].
 */
internal fun localServerModule(dataRoot: Path, engineVersion: String): Module = module {
    single<ServerProcess> { MinecraftServer.process() }
    single<ContentCatalog> { YamlContentCatalog(dataRoot) }
    single<ReplayReader> { JsonReplayReader() }
    single<Clock> { Clock.systemDefaultZone() }
    single<TraceFiles> { JsonlTraceFiles(Path.of("run", "traces"), get()) }
    single(ENGINE_VERSION_QUALIFIER) { engineVersion }
    single<(UnitDef) -> Boolean>(HAS_MODEL_QUALIFIER) {
        { unitDef -> MODELS_DIR.resolve("${unitDef.model}.bbmodel").isRegularFile() }
    }
}
