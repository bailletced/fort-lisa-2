package fortlisa.apps.cli

import fortlisa.battle.application.port.ReplayWriter
import fortlisa.battle.application.reader.ReplayReader
import fortlisa.battle.application.usecase.ReplayBattle
import fortlisa.battle.application.usecase.RunBattle
import fortlisa.battle.application.usecase.VerifyReplay
import fortlisa.battle.infra.content.YamlContentCatalog
import fortlisa.battle.infra.trace.JsonReplayReader
import fortlisa.battle.infra.trace.JsonReplayWriter
import fortlisa.battle.infra.trace.JsonlTraceSink
import org.koin.core.module.Module
import org.koin.dsl.module
import java.io.PrintStream
import java.nio.file.Path

/**
 * The Koin module of the CLI (ADR 0022): the replay adapters, the commands and the Cli. The data root is known only
 * once `--data` is parsed. So the catalog and the use cases over it are built per run, by the functions the commands
 * receive; so is the trace sink of `--trace`. [out] receives the machine lines, [err] the `ERROR` lines.
 */
internal fun cliModule(out: PrintStream, err: PrintStream): Module = module {
    single<ReplayReader> { JsonReplayReader() }
    single<ReplayWriter> { JsonReplayWriter() }

    factory { RunCommand(out, ::runBattleOn, traceSinkFor = ::JsonlTraceSink, replayWriter = get()) }
    factory { ReplayCommand(out, ::replayBattleOn, traceSinkFor = ::JsonlTraceSink, replayReader = get()) }
    factory { VerifyCommand(out, ::verifyReplayOn, replayReader = get()) }
    factory { GoldenCommand(out, ::runBattleOn, replayWriter = get()) }
    // Bench times MatchSession itself, without a use case: it receives the catalog and the engine version.
    factory { BenchCommand(out, contentCatalogFor = ::YamlContentCatalog, engineVersion = EngineVersion.value) }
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

private fun runBattleOn(dataRoot: Path) = RunBattle(YamlContentCatalog(dataRoot), EngineVersion.value)

private fun replayBattleOn(dataRoot: Path) = ReplayBattle(YamlContentCatalog(dataRoot), EngineVersion.value)

private fun verifyReplayOn(dataRoot: Path) = VerifyReplay(YamlContentCatalog(dataRoot), EngineVersion.value)
