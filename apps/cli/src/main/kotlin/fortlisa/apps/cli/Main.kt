package fortlisa.apps.cli

import kotlin.system.exitProcess

fun main(args: Array<String>) {
    exitProcess(Cli(System.out, System.err).execute(args.toList()))
}
