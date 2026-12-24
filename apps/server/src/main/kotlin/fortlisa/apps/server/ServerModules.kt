package fortlisa.apps.server

import fortlisa.apps.server.command.BattleCommand
import fortlisa.apps.server.command.DebugCommand
import fortlisa.apps.server.command.ReplayCommand
import fortlisa.apps.server.command.ScenarioCommand
import fortlisa.apps.server.command.TraceCommand
import fortlisa.apps.server.debug.NavDebugOverlay
import fortlisa.apps.server.render.FallbackRenderer
import fortlisa.apps.server.render.PlaceholderRenderer
import fortlisa.apps.server.render.ProjectileRenderer
import fortlisa.apps.server.render.RenderDriver
import fortlisa.apps.server.render.wsee.WseeRenderer
import fortlisa.apps.server.runner.JsonlTraceFiles
import fortlisa.apps.server.runner.MatchRunner
import fortlisa.apps.server.runner.TraceFiles
import fortlisa.battle.application.reader.ContentCatalog
import fortlisa.battle.application.reader.ReplayReader
import fortlisa.battle.domain.api.ProjectileView
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.UnitDef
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

/** Qualifies the `(UnitDef) -> Boolean` telling whether a unit type has a converted model (FallbackRenderer). */
internal val HAS_MODEL_QUALIFIER: Qualifier = named("hasModel")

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
    single {
        val placeholderRenderer = PlaceholderRenderer(get<InstanceContainer>())
        val renderer = FallbackRenderer(get<WseeRenderer>(), placeholderRenderer, get(HAS_MODEL_QUALIFIER))
        // Projectiles are not shown yet: feat/server-projectiles brings their renderer.
        val projectileRenderer = object : ProjectileRenderer {
            override fun spawn(projectile: ProjectileView, target: UnitView?) = Unit

            override fun update(projectile: ProjectileView, target: UnitView?) = Unit

            override fun despawn(projectileId: Int) = Unit

            override fun clear() = Unit
        }
        MatchRunner(RenderDriver(renderer, projectileRenderer), get(ENGINE_VERSION_QUALIFIER), get(), get<ArenaStage>())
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
            wseeRenderer = get(),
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
        single<(UnitDef) -> Boolean>(HAS_MODEL_QUALIFIER) {
            { unitDef -> modelsDir.resolve("${unitDef.model}.bbmodel").isRegularFile() }
        }
    }
