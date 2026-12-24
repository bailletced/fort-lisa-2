package fortlisa.apps.cli

import fortlisa.battle.application.port.ReplayWriter
import fortlisa.battle.application.reader.ReplayReader
import org.junit.jupiter.api.io.TempDir
import org.koin.dsl.koinApplication
import java.io.OutputStream
import java.io.PrintStream
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * ADR 0022: Koin resolves at run time, so a missing or mistyped definition of cliModule must fail here rather than in
 * front of a user. The outputs of the commands are CliTest's.
 */
class CliModuleTest {
    @TempDir
    lateinit var dir: Path

    private val discard = PrintStream(OutputStream.nullOutputStream())

    @Test
    fun `cliModule resolves every root type`() {
        val koin = koinApplication { modules(cliModule(discard, discard)) }.koin

        koin.get<Cli>()
        koin.get<ReplayReader>()
        koin.get<ReplayWriter>()
        koin.get<RunCommand>()
        koin.get<ReplayCommand>()
        koin.get<VerifyCommand>()
        koin.get<GoldenCommand>()
        koin.get<BenchCommand>()
    }

    @Test
    fun `every command reads the content of the data root it is given`() {
        // A data root whose only scenario exists nowhere else: a command that ignored --data would not find it.
        val dataRoot = dir.resolve("data")
        for (folder in listOf("units", "arenas")) {
            Path.of("data", folder).toFile().copyRecursively(dataRoot.resolve(folder).toFile())
        }
        val scenario = Path.of("data/scenarios/pikemen-vs-troll.yaml").readText()
            .replace("id: pikemen-vs-troll", "id: $SCENARIO")
        dataRoot.resolve("scenarios").createDirectories().resolve("$SCENARIO.yaml").writeText(scenario)
        val data = arrayOf("--data", dataRoot.toString())
        val replay = dir.resolve("wiring.replay.json").toString()
        fun cli(vararg args: String): Int =
            koinApplication { modules(cliModule(discard, discard)) }.koin.get<Cli>().execute(args.toList())

        val codes = listOf(
            cli("run", "--scenario", SCENARIO, "--replay-out", replay, *data),
            cli("replay", replay, *data),
            cli("verify", replay, *data),
            cli("golden", SCENARIO, *data),
            cli("bench", "--scenario", SCENARIO, "--ticks", "1", "--warmup", "0", "--runs", "1", *data),
        )

        // 2 would be the content error of a command reading data/; bench returns 1 below 1 000 ticks played.
        assertEquals(listOf(0, 0, 0, 0, 1), codes)
    }

    private companion object {
        const val SCENARIO = "wiring-only"
    }
}
