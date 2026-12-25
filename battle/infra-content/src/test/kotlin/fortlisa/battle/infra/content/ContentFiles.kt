package fortlisa.battle.infra.content

import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText

/**
 * A small valid data root, written into a test's temporary directory. Tests replace one file to inject the
 * problem they check; the values follow docs/data-formats.md.
 */
object ContentFiles {
    val FOOTMAN = """
        id: footman
        model: footman
        tags: [infantry]
        cost: 10
        hp: 120
        radius: 0.4
        speed: 4.0
        armor: { hack: 0.2, pierce: 0.2, crush: 0.1 }
        animations: { idle: idle, move: walk, death: death, flee: flee }
        abilities:
          - { id: sword_slash, kind: melee_strike, range: 0.6, windupTicks: 8, recoverTicks: 6,
              cooldownTicks: 20, damage: { type: hack, base: 16 }, animation: slash }
    """.trimIndent()

    val TROLL = """
        id: troll
        model: troll
        tags: [large]
        cost: 60
        hp: 600
        radius: 1.2
        speed: 2.2
        armor: { hack: 0.3, pierce: 0.7, crush: 0.1 }
        deathTicks: 40
        animations: { idle: idle, move: walk, death: death, flee: flee, climb: climb, swim: swim }
        abilities:
          - { id: troll_smash, kind: cleave_knockback, range: 1.5, windupTicks: 14, recoverTicks: 10,
              cooldownTicks: 50, damage: { type: crush, base: 30 }, animation: smash,
              arc: 120, maxTargets: 5, knockback: { distance: 3.0, height: 1.5, ticks: 8 },
              utility: { base: 1.0, perExtraTarget: 0.5 } }
    """.trimIndent()

    val FLAT_SMALL = """
        id: flat-small
        size: { x: 64, z: 40 }
        floorY: 64
        floorBlock: grass_block
        border: { block: stone_bricks, height: 2 }
        deployZones:
          red:  { minX: 2,  maxX: 18, minZ: 2, maxZ: 37 }
          blue: { minX: 45, maxX: 61, minZ: 2, maxZ: 37 }
    """.trimIndent()

    val DUEL = """
        id: duel
        arena: flat-small
        seed: 1
        armies:
          red:
            - { unit: footman, at: [12.0, 20.0], count: 3, rows: 1, spacing: 1.0 }
          blue:
            - { unit: troll, at: [52.0, 20.0] }
    """.trimIndent()

    /** Writes footman, troll, flat-small and the `duel` scenario, then [overrides] (path relative to [root] → text). */
    fun write(root: Path, vararg overrides: Pair<String, String>): Path {
        val files = mapOf(
            "units/footman.yaml" to FOOTMAN,
            "units/troll.yaml" to TROLL,
            "arenas/flat-small.yaml" to FLAT_SMALL,
            "scenarios/duel.yaml" to DUEL,
        ) + overrides
        for ((path, text) in files) {
            val file = root.resolve(path)
            file.parent.createDirectories()
            file.writeText(text + "\n")
        }
        return root
    }
}
