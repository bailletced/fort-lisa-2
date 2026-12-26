package fortlisa.battle.infra.content

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlException
import com.charleskorn.kaml.YamlMap
import fortlisa.battle.application.reader.ContentCatalog
import fortlisa.battle.application.reader.Fingerprints
import fortlisa.battle.application.reader.ResolvedScenario
import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.api.Match
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.def.ArmyEntry
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.ScenarioDef
import fortlisa.battle.domain.def.UnitDef
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readBytes

/**
 * Content of a data root (`data/` by default) read from strict YAML (data-formats.md). Every call reads the files
 * again, so an edited file is seen by the next [resolve]. Paths in errors and fingerprints are relative to the
 * data root, with `/` (`units/footman.yaml`).
 */
class YamlContentCatalog(private val dataRoot: Path, private val modelValidator: ModelValidator = ModelValidator()) :
    ContentCatalog {

    override fun scenarioIds(): List<String> = yamlFiles(SCENARIOS).map { it.removeSuffix(YAML) }.sorted()

    override fun resolve(scenarioId: String): ResolvedScenario {
        val scenarioFile = scenarioId.takeIf { ScenarioYaml.ID.matches(it) }
            ?.let { readContentFile("$SCENARIOS/$it$YAML") }
            ?: failIn("$SCENARIOS/$scenarioId$YAML", null, "unknown scenario '$scenarioId'")
        val scenarioFields = parse(scenarioFile)
        val scenario = ScenarioYaml.read(scenarioFields)
        checkFileName(scenarioFields, scenario.id)

        val arenaFile = scenario.arenaId.takeIf { ArenaYaml.ID.matches(it) }
            ?.let { readContentFile("$ARENAS/$it$YAML") }
            ?: scenarioFields.fail("arena", "unknown arena '${scenario.arenaId}'")
        val arenaFields = parse(arenaFile)
        val arena = ArenaYaml.read(arenaFields)
        checkFileName(arenaFields, arena.id)

        val unitFiles = yamlFiles(UNITS).sorted().mapNotNull { readContentFile("$UNITS/$it") }
        val unitTypes = unitFiles.map(::readUnit).sortedBy { it.id }
        checkUnitReferences(scenarioFields, scenario, unitTypes)

        val definition = MatchDefinition(arena = arena, unitTypes = unitTypes, scenario = scenario)
        checkConstructsAMatch(scenarioFile.path, definition)
        return ResolvedScenario(
            definition = definition,
            fingerprints = Fingerprints(
                arenaSha256 = Sha256.ofFile(arenaFile.bytes),
                scenarioSha256 = Sha256.ofFile(scenarioFile.bytes),
                contentSha256 = Sha256.ofContent(unitFiles.map { it.path to it.bytes }),
            ),
        )
    }

    private fun readUnit(unitFile: ContentFile): UnitDef {
        val fields = parse(unitFile)
        val unit = UnitYaml.read(fields)
        checkFileName(fields, unit.id)
        modelValidator.validate(unitFile.path, unit)
        return unit
    }

    private fun checkUnitReferences(scenarioFields: YamlFields, scenario: ScenarioDef, unitTypes: List<UnitDef>) {
        val known = unitTypes.map { it.id }.toSet()
        for ((keyPath, unit) in unitReferences(scenario)) {
            if (unit !in known) scenarioFields.fail(keyPath, "unknown unit '$unit'")
        }
    }

    /** Every unit id of a scenario, by key path. */
    private fun unitReferences(scenario: ScenarioDef): List<Pair<String, String>> = buildList {
        fun addArmy(keyPath: String, army: List<ArmyEntry>) =
            army.forEachIndexed { index, entry -> add("$keyPath[$index].unit" to entry.unit) }
        for (team in Team.entries) addArmy("armies.${team.name.lowercase()}", scenario.armies.getValue(team))
        val siege = scenario.siege ?: return@buildList
        add("siege.banner" to siege.banner)
        add("siege.hero.unit" to siege.hero.unit)
        siege.waves.forEachIndexed { index, wave -> addArmy("siege.waves[$index].army", wave.army) }
        val dwelling = siege.dwelling ?: return@buildList
        add("siege.dwelling.companion.unit" to dwelling.companion.unit)
        addArmy("siege.dwelling.garrison", dwelling.garrison)
        addArmy("siege.dwelling.lurkers", dwelling.lurkers)
        dwelling.ruins.forEachIndexed { index, ruin -> addArmy("siege.dwelling.ruins[$index].garrison", ruin.garrison) }
    }

    /** data-formats.md §Règles communes: the Match constructor validates the definition (engine.md §4). */
    private fun checkConstructsAMatch(scenarioPath: String, definition: MatchDefinition) {
        try {
            Match(definition, definition.scenario.seed)
        } catch (e: InvalidMatchDefinition) {
            failIn(scenarioPath, null, "${e.rule}: ${e.message}", e)
        }
    }

    /** data-formats.md §Règles communes: the file name is `id` + `.yaml`. */
    private fun checkFileName(fields: YamlFields, id: String) {
        val expected = fields.file.substringAfterLast('/').removeSuffix(YAML)
        if (id != expected) fields.fail("id", "id '$id' differs from the file name '$expected$YAML'")
    }

    private fun yamlFiles(directory: String): List<String> {
        val path = dataRoot.resolve(directory)
        if (!path.isDirectory()) failIn(directory, null, "directory missing in $dataRoot")
        return path.listDirectoryEntries("*$YAML").filter { it.isRegularFile() }.map { it.name }
    }

    private fun readContentFile(relativePath: String): ContentFile? {
        val path = dataRoot.resolve(relativePath)
        return if (Files.isRegularFile(path)) ContentFile(relativePath, path.readBytes()) else null
    }

    private fun parse(contentFile: ContentFile): YamlFields {
        val root = try {
            Yaml.default.parseToYamlNode(decodeUtf8(contentFile))
        } catch (e: YamlException) {
            failIn(contentFile.path, null, "invalid YAML: ${e.message}", e)
        }
        val map = root as? YamlMap ?: failIn(contentFile.path, null, "expected a mapping")
        return YamlFields(contentFile.path, "", map)
    }

    /** data-formats.md §Règles communes: files are UTF-8; a malformed byte is an error, not a replacement character. */
    private fun decodeUtf8(contentFile: ContentFile): String = try {
        Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(contentFile.bytes)).toString()
    } catch (e: CharacterCodingException) {
        failIn(contentFile.path, null, "not valid UTF-8", e)
    }

    /** A file of the data root: its path relative to the root, with `/`, and its raw bytes. */
    private class ContentFile(val path: String, val bytes: ByteArray)

    private companion object {
        const val YAML = ".yaml"
        const val UNITS = "units"
        const val ARENAS = "arenas"
        const val SCENARIOS = "scenarios"
    }
}
