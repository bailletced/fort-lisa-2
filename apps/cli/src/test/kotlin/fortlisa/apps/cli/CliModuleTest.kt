package fortlisa.apps.cli

import fortlisa.battle.application.port.ReplayWriter
import fortlisa.battle.application.port.TraceSink
import fortlisa.battle.application.reader.ContentCatalog
import fortlisa.battle.application.reader.ReplayReader
import fortlisa.battle.application.usecase.ReplayBattle
import fortlisa.battle.application.usecase.RunBattle
import fortlisa.battle.application.usecase.VerifyReplay
import org.junit.jupiter.api.io.TempDir
import org.koin.core.parameter.parametersOf
import org.koin.dsl.koinApplication
import java.io.OutputStream
import java.io.PrintStream
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * ADR 0022: Koin resolves at run time, so a missing or mistyped definition of cliModule must fail here rather than in
 * front of a user. Every root type is resolved; the factories taking the data root get one.
 */
class CliModuleTest {
    @TempDir
    lateinit var dir: Path

    @Test
    fun `cliModule resolves the Cli, its adapters and the use cases of a data root`() {
        val discard = PrintStream(OutputStream.nullOutputStream())
        val koin = koinApplication { modules(cliModule(discard, discard)) }.koin
        val dataRoot = Path.of("data")

        koin.get<Cli>()
        koin.get<ReplayReader>()
        koin.get<ReplayWriter>()
        koin.get<RunBattle> { parametersOf(dataRoot) }
        koin.get<ReplayBattle> { parametersOf(dataRoot) }
        koin.get<VerifyReplay> { parametersOf(dataRoot) }
        koin.get<TraceSink> { parametersOf(dir.resolve("wiring.jsonl")) }.close()

        // The parameter reaches the adapter: the catalog reads the scenarios of the given root.
        assertTrue(koin.get<ContentCatalog> { parametersOf(dataRoot) }.scenarioIds().isNotEmpty())
    }
}
