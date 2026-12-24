package fortlisa.apps.cli

import fortlisa.battle.application.port.ReplayWriter
import fortlisa.battle.application.port.TraceSink
import fortlisa.battle.application.reader.ContentCatalog
import fortlisa.battle.application.reader.ReplayReader
import fortlisa.battle.application.usecase.ReplayBattle
import fortlisa.battle.application.usecase.RunBattle
import fortlisa.battle.application.usecase.VerifyReplay
import fortlisa.battle.infra.content.YamlContentCatalog
import fortlisa.battle.infra.trace.JsonReplayReader
import fortlisa.battle.infra.trace.JsonReplayWriter
import fortlisa.battle.infra.trace.JsonlTraceSink
import org.koin.core.module.Module
import org.koin.core.parameter.parametersOf
import org.koin.core.qualifier.named
import org.koin.dsl.module
import java.io.PrintStream
import java.nio.file.Path

/**
 * The Koin module of the CLI (ADR 0022): the adapters of `battle:infra-*`, the use cases and the commands. The data
 * root is known only once `--data` is parsed: the catalog and the use cases are factories taking it as parameter,
 * and the commands receive them as functions. [out] receives the machine lines, [err] the `ERROR` lines.
 */
internal fun cliModule(out: PrintStream, err: PrintStream): Module = module {
    single(named(ENGINE_VERSION)) { EngineVersion.value }
    single<ReplayReader> { JsonReplayReader() }
    single<ReplayWriter> { JsonReplayWriter() }
    factory<TraceSink> { (location: Path) -> JsonlTraceSink(location) }
    factory<ContentCatalog> { (dataRoot: Path) -> YamlContentCatalog(dataRoot) }
    factory { (dataRoot: Path) -> RunBattle(get { parametersOf(dataRoot) }, get(named(ENGINE_VERSION))) }
    factory { (dataRoot: Path) -> ReplayBattle(get { parametersOf(dataRoot) }, get(named(ENGINE_VERSION))) }
    factory { (dataRoot: Path) -> VerifyReplay(get { parametersOf(dataRoot) }, get(named(ENGINE_VERSION))) }

    factory {
        RunCommand(
            out,
            runBattleFor = { dataRoot -> get { parametersOf(dataRoot) } },
            traceSinkFor = { location -> get { parametersOf(location) } },
            replayWriter = get(),
        )
    }
    factory {
        ReplayCommand(
            out,
            replayBattleFor = { dataRoot -> get { parametersOf(dataRoot) } },
            traceSinkFor = { location -> get { parametersOf(location) } },
            replayReader = get(),
        )
    }
    factory {
        VerifyCommand(out, verifyReplayFor = { dataRoot -> get { parametersOf(dataRoot) } }, replayReader = get())
    }
    factory {
        GoldenCommand(out, runBattleFor = { dataRoot -> get { parametersOf(dataRoot) } }, replayWriter = get())
    }
    factory {
        BenchCommand(
            out,
            contentCatalogFor = { dataRoot -> get { parametersOf(dataRoot) } },
            engineVersion = get(named(ENGINE_VERSION)),
        )
    }
    factory {
        val commands = listOf(
            get<RunCommand>(),
            get<ReplayCommand>(),
            get<VerifyCommand>(),
            get<GoldenCommand>(),
            get<BenchCommand>(),
        )
        Cli(out, err, commands)
    }
}

/** Qualifies the engine version string (docs/data-formats.md §Empreintes) among the definitions. */
private const val ENGINE_VERSION = "engineVersion"
