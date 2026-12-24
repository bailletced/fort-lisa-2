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
    // The composition root (ADR 0022): the only place that asks Koin for an object.
    val cli = koinApplication { modules(cliModule(out, err)) }.koin.get<Cli>()
    exitProcess(cli.execute(args.toList()))
}
