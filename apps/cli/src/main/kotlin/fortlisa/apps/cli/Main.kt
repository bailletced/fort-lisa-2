package fortlisa.apps.cli

import org.koin.dsl.koinApplication
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.PrintStream
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    // UTF-8 whatever the console locale: the WARN line of tooling.md §CLI carries a '→'.
    val out = PrintStream(FileOutputStream(FileDescriptor.out), true, Charsets.UTF_8)
    val err = PrintStream(FileOutputStream(FileDescriptor.err), true, Charsets.UTF_8)
    // Composition root (ADR 0022): objects come from Koin here, by constructor injection everywhere else.
    val cli = koinApplication {
        allowOverride(false)
        modules(cliModule(out, err))
    }.koin.get<Cli>()
    exitProcess(cli.execute(args.toList()))
}
