package fortlisa.apps.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.CliktError
import com.github.ajalt.clikt.core.ProgramResult
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.core.parse
import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.output.ParameterFormatter
import fortlisa.battle.application.reader.ContentException
import java.io.IOException
import java.io.PrintStream
import java.nio.file.FileSystemException
import java.util.Properties

/**
 * The headless entry point (docs/tooling.md §CLI): one machine line per result, starting with an upper-case keyword.
 * A content or argument error prints `ERROR <file|argument>: <message>` on [err] and returns 2.
 */
class Cli(private val out: PrintStream, private val err: PrintStream) {
    /** Runs one command line and returns its exit code. */
    fun execute(args: List<String>): Int {
        val root = Root().subcommands(
            RunCommand(out),
            ReplayCommand(out),
            VerifyCommand(out),
            GoldenCommand(out),
            BenchCommand(out),
        )
        return try {
            root.parse(args)
            0
        } catch (e: ProgramResult) {
            e.statusCode
        } catch (e: UsageError) {
            val localization = (e.context ?: root.currentContext).localization
            error(e.paramName ?: "argument", e.formatMessage(localization, ParameterFormatter.Plain))
        } catch (e: CliktError) {
            // --help and the like: not an error, unless clikt says so.
            out.println(root.getFormattedHelp(e))
            e.statusCode
        } catch (e: ContentException) {
            error(e.file, e.message.orEmpty().removePrefix("${e.file}: "))
        } catch (e: CliArgumentException) {
            error(e.argument, e.message.orEmpty())
        } catch (e: FileSystemException) {
            error(e.file ?: "argument", e.reason ?: e.javaClass.simpleName)
        } catch (e: IOException) {
            error("argument", e.toString())
        }
    }

    private fun error(subject: String, message: String): Int {
        err.println("ERROR $subject: $message")
        return ARGUMENT_ERROR
    }

    /** Without a subcommand, an argument error like any other (docs/tooling.md §CLI), not clikt's help. */
    private class Root : CliktCommand(name = "cli") {
        override val invokeWithoutSubcommand = true

        override fun run() {
            if (currentContext.invokedSubcommand == null) throw UsageError("missing command", paramName = "command")
        }
    }

    private companion object {
        const val ARGUMENT_ERROR = 2
    }
}

/** An argument that names something unusable, such as a replay without expected outcome given to `verify`. */
internal class CliArgumentException(val argument: String, message: String) : RuntimeException(message)

/** `engineVersion` (docs/data-formats.md §Empreintes): the `version` of gradle.properties, written at build time. */
internal object EngineVersion {
    val value: String by lazy {
        val properties = Properties()
        val stream = checkNotNull(EngineVersion::class.java.getResourceAsStream("engine.properties")) {
            "engine.properties is missing from the CLI resources"
        }
        stream.use(properties::load)
        checkNotNull(properties.getProperty("version")) { "engine.properties has no version" }
    }
}
