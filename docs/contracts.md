# Contrats (normatif)

Source de vérité des types partagés entre modules. J0 les transcrit en Kotlin avec une **sémantique identique** (J0 peut ajouter des valeurs initiales, des `private set` ou reformater, mais ne change aucun nom, type ni comportement), corps compris quand ils sont donnés, et laisse des `TODO("stream X")` ailleurs. Ensuite, toute modification passe par une PR `contract: …` qui met à jour ce fichier et le code dans le même commit.

**Fichiers contrats :**
- `battle/domain/src/main/kotlin/fortlisa/battle/domain/{api,def,core}/**` (C1, C1b, C2)
- `battle/domain/src/main/kotlin/fortlisa/battle/domain/nav/{NavGrid,Navigation,UnitPaths,Route}.kt` : **signatures** seulement (C1b). J0 implémente `of`, `cell` et `isValid` ; B en est ensuite propriétaire (optimisation, relief à J3)
- `battle/application/src/main/kotlin/fortlisa/battle/application/{reader,port,replay,session,usecase}/**` (C5 : signatures seulement, les corps appartiennent à D)
- `apps/server/src/main/kotlin/fortlisa/apps/server/render/{UnitRenderer,ProjectileRenderer}.kt` (C4)
- `battle/infra-trace/src/main/resources/trace-v1.schema.json` (C3)

Le stream E (visualiseur) n'a besoin que de C3.

---

## C1 — API publique du moteur (`fortlisa.battle.domain.api`)

```kotlin
package fortlisa.battle.domain.api

enum class Team { RED, BLUE }                       // JSON/YAML : "red", "blue"
enum class MatchPhase { DEPLOY, BATTLE, ENDED }     // "deploy", "battle", "ended"
enum class UnitStateKind { IDLE, MOVING, WINDUP, RECOVER, KNOCKED_BACK, DEAD, CHARGING }   // "idle" … "charging"
enum class BehaviorKind { ENGAGE, FLEE, AVOID, ADVANCE, HOLD }                            // "engage" … "hold"
enum class DamageType { HACK, PIERCE, CRUSH }       // "hack", "pierce", "crush"
enum class UnitTag { INFANTRY, RANGED, LARGE }      // "infantry", "ranged", "large" — ensemble fermé
enum class EndReason { ELIMINATION, TIMEOUT, OBJECTIVE }   // "elimination", "timeout", "objective" (siège, engine.md §11)
enum class ArmyOrder { RALLY, STAND, ASSAULT }      // "rally", "stand", "assault"
enum class Gift { COURAGE, JUSTICE, PATIENCE }              // engine.md §12
enum class Affliction { MARKED, SHOCKED, SLOWED, FROZEN }
enum class HandAction { CHOOSE_GIFT, TAKE_SHARD, TAKE_WEAPON, RAISE_RUIN }
// Égalité = winner null, écrit `null` en JSON ; le mot "draw" n'apparaît que dans la ligne RESULT du CLI.

sealed interface Command { val playerId: Int }
data class StartBattle(override val playerId: Int) : Command      // ignorée hors DEPLOY
/** engine.md §11 ; ignorées hors d'un siège. */
sealed interface SiegeCommand : Command
data class JoinSiege(override val playerId: Int) : SiegeCommand
data class LeaveSiege(override val playerId: Int) : SiegeCommand
data class MoveHero(override val playerId: Int, val x: Double, val z: Double,
                    val elevation: Double, val yaw: Double) : SiegeCommand     // elevation : blocs au-dessus du sol de l'arène
data class HeroStrike(override val playerId: Int, val ability: Int) : SiegeCommand   // BLOW = 0, SKILL = 1
data class OrderArmy(override val playerId: Int, val order: ArmyOrder) : SiegeCommand
data class Interact(override val playerId: Int) : SiegeCommand                     // ce que HeroView.atHand annonce (engine.md §12)

/** Lecture seule d'une partie : ce que voient la couche application et les apps. */
interface MatchView {
    val tick: Int                 // -1 avant le premier step()
    val phase: MatchPhase
    val battleStartTick: Int?     // tick où StartBattle a été appliquée
    val stateHash: Long           // 0 avant le premier step()
    val result: MatchResult?      // = world.result après le dernier step()
}

/** Agrégat racine. Le constructeur valide la définition (engine.md §4) et lève InvalidMatchDefinition. */
class Match(definition: MatchDefinition, seed: Long, debug: Boolean = false) : MatchView {
    fun submit(command: Command)  // appliquée au step suivant, dans l'ordre de soumission
    fun step(): TickOutput        // IllegalStateException si phase == ENDED
}

class InvalidMatchDefinition(val rule: String, message: String) : RuntimeException(message)   // rule = nom de la classe de règle

data class MatchResult(val winner: Team?, val endTick: Int, val reason: EndReason)

data class TickOutput(
    val tick: Int,
    val phase: MatchPhase,
    val units: List<UnitView>,             // triée par id ; inclut les DEAD jusqu'à leur retrait
    val projectiles: List<ProjectileView>, // triée par id
    val events: List<BattleEvent>,         // ordre d'émission (engine.md §2)
    val stateHash: Long,
    val debug: DebugInfo?,                 // non nul ssi Match(debug = true)
    val siege: SiegeView? = null,          // non nul ssi le scénario est un siège
)   // TickOutput et ses listes sont des objets neufs à chaque tick : le consommateur peut les conserver

data class SiegeView(val wave: Int, val waveCount: Int, val enemies: Int,      // vagues arrivées, sur waveCount
                     val restTicks: Int?,                    // avant la prochaine ; null avant la bataille, si des attaquants vivent, ou s'il n'en reste pas
                     val order: ArmyOrder?, val heroes: List<HeroView>,       // heroes : dans l'ordre d'arrivée
                     val dwelling: DwellingView?,                      // non nul ssi le siège a une demeure (engine.md §12)
                     val blazes: List<BlazeView> = emptyList())        // engine.md §6.6, ordre de lancement
data class BlazeView(val ownerId: Int, val x: Double, val y: Double, val z: Double,
                     val dirX: Double, val dirZ: Double, val width: Double)
data class HeroView(val playerId: Int, val unitId: Int?,     // null : tombé, ou pas encore apparu
                    val respawnTicks: Int, val cooldowns: List<Int>,          // cooldowns : ordre de def.abilities ; vide si tombé
                    val atHand: AtHand? = null, val weapon: Int? = null,      // weapon : index de la capacité qui remplace le coup
                    val gifts: List<Gift> = emptyList(), val offer: List<Gift> = emptyList())   // offer[k] est sur l'autel k
data class AtHand(val action: HandAction, val subject: String?, val isReady: Boolean)
data class DwellingView(val lightId: Int?, val isLightSet: Boolean, val isLightFollowed: Boolean, val shards: Int,
                        val shardsLeft: List<PlaceDef>, val raisedRuins: List<String>)

data class UnitView(
    val id: Int, val team: Team, val type: String,
    val x: Double, val y: Double, val z: Double, val yaw: Double,
    val state: UnitStateKind, val hp: Double, val maxHp: Double,
    val targetId: Int?, val animation: String, val animationStartTick: Int,
    val behavior: BehaviorKind,
)
data class ProjectileView(val id: Int, val ownerId: Int, val targetId: Int,
                          val x: Double, val y: Double, val z: Double)

/** Événements de domaine. Noms JSON = noms des classes. */
sealed interface BattleEvent
data object BattleStarted : BattleEvent
data class UnitSpawned(val unitId: Int) : BattleEvent
data class StateChanged(val unitId: Int, val from: UnitStateKind, val to: UnitStateKind) : BattleEvent
data class AttackStarted(val unitId: Int, val targetId: Int?, val abilityId: String) : BattleEvent   // null : un héros
data class ProjectileLaunched(val projectileId: Int, val ownerId: Int, val targetId: Int) : BattleEvent
data class ProjectileExpired(val projectileId: Int) : BattleEvent
data class Damaged(val sourceId: Int, val targetId: Int, val amount: Double,
                   val type: DamageType, val hpAfter: Double) : BattleEvent
data class KnockedBack(val unitId: Int, val sourceId: Int, val dirX: Double, val dirZ: Double,
                       val distance: Double, val ticks: Int) : BattleEvent
data class Frightened(val unitId: Int, val sourceId: Int, val ticks: Int) : BattleEvent
sealed interface DwellingEvent : BattleEvent { val unitId: Int }        // engine.md §12
data class Interacted(override val unitId: Int, val action: HandAction, val subject: String?) : DwellingEvent
data class Afflicted(override val unitId: Int, val sourceId: Int, val affliction: Affliction, val ticks: Int) : DwellingEvent
data class Died(val unitId: Int, val killerId: Int?) : BattleEvent
data class Removed(val unitId: Int) : BattleEvent
data class MatchEnded(val winner: Team?, val reason: EndReason) : BattleEvent

data class DebugInfo(val decisions: List<DecisionTrace>, val steering: List<SteeringTrace>)
data class DecisionTrace(val unitId: Int, val chosenTargetId: Int?, val topCandidates: List<ScoredId>,  // ≤ 3, score croissant puis id
                         val chosenAbilityId: String?, val abilityUtilities: List<ScoredAbility>)   // capacités prêtes seulement, ordre de def.abilities
data class ScoredId(val id: Int, val score: Double)
data class ScoredAbility(val abilityId: String, val utility: Double)
data class SteeringTrace(val unitId: Int, val desiredX: Double, val desiredZ: Double,
                         val separationX: Double, val separationZ: Double)   // blocs/tick
```

## C2 — Définitions (`fortlisa.battle.domain.def`)

Les `Map` ne servent qu'à la recherche. Pour itérer, on passe par des listes triées.

```kotlin
package fortlisa.battle.domain.def

data class MatchDefinition(val arena: ArenaDef, val unitTypes: List<UnitDef>,   // triée par id
                           val scenario: ScenarioDef)
data class ArenaDef(val id: String, val sizeX: Int, val sizeZ: Int, val floorY: Int,
                    val floorBlock: String, val borderBlock: String, val borderHeight: Int,
                    val deployZones: Map<Team, CellRect>,
                    val places: Map<String, PlaceDef> = emptyMap(),
                    val terrain: List<TerrainZone> = emptyList()) {   // la dernière zone l'emporte
    fun with(zones: List<TerrainZone>): ArenaDef                       // ces zones par-dessus
    fun terrainAt(i: Int, j: Int): Terrain                             // GROUND hors de toute zone
    fun wallHeightAt(i: Int, j: Int): Int                              // du mur, ou de celui de l'échelle ; 0 sinon
    val highestWall: Int                                               // bordure comprise
    val towerHeight: Int                                               // blocs affichés : highestWall + Tuning.TOWER_RISE
    fun wallsBeside(i: Int, j: Int): List<CellRect>                    // cases de mur à l'ouest, l'est, le nord, puis le sud
    fun wallBeside(i: Int, j: Int): CellRect?                          // la première
}
enum class Terrain { GROUND, WALL, WATER, LADDER, TOWER }
data class TerrainZone(val terrain: Terrain, val cells: CellRect,
                       val height: Int? = null)                        // d'un mur ; null : borderHeight
data class PlaceDef(val x: Double, val z: Double)
/** own_base, enemy_base, ou un nom de ArenaDef.places ; null si l'arène ne le connaît pas (engine.md §5.1). */
object Place { fun find(arena: ArenaDef, name: String, team: Team): PlaceDef? }
data class CellRect(val minX: Int, val maxX: Int, val minZ: Int, val maxZ: Int) {   // bornes incluses
    fun contains(i: Int, j: Int): Boolean
}
data class UnitDef(
    val id: String, val model: String, val tags: Set<UnitTag>, val cost: Int,
    val hp: Double, val radius: Double, val speed: Double,         // speed en blocs/s
    val armor: Map<DamageType, Double>, val preferredRange: Double?,
    val targeting: TargetingDef, val abilities: List<AbilityDef>,  // ordre significatif
    val animations: AnimationSet, val deathTicks: Int,
    val perception: PerceptionDef? = null,                // null : toute l'arène est perçue
    val behaviors: List<BehaviorDef> = BehaviorDef.DEFAULT,        // engage, enemy_perceived ; ordre significatif
    val traversal: Map<Terrain, Double> = emptyMap(),     // WATER, LADDER : coût d'un bloc, 1 au sol
    val altitude: Double = 0.0,                           // > 0 : l'unité vole, sans traversal
    val isSteady: Boolean = false,                        // ni projetée ni interrompue (engine.md §6.3)
) {
    val flies: Boolean
    fun indexOf(abilityId: String): Int                   // -1 sans cette capacité
    fun isFinisher(ability: Int): Boolean                 // dernier coup d'une chaîne (engine.md §11)
    val crossings: Map<Terrain, Double>                   // traversal ; en vol, tout à 1 sauf TOWER
}
data class PerceptionDef(val radius: Double, val leash: Double, val alarm: Double = 0.0)   // blocs, bord à bord
sealed interface BehaviorDef {
    val placeId: String?                                          // de Advance et Lead
    data class Engage(val condition: EnemyCondition) : BehaviorDef
    data class Avoid(val condition: EnemyCondition) : BehaviorDef
    data class Advance(val to: String) : BehaviorDef              // un nom de Place
    data class Lead(val to: String) : BehaviorDef                 // comme Advance, en attendant qui la suit (engine.md §5.1)
    data object Obey : BehaviorDef                                // l'ordre donné à l'armée (engine.md §11)
    data object Hold : BehaviorDef
}
enum class EnemyCondition { ENEMY_PERCEIVED, ATTACKED, BANNER }   // "enemy_perceived", "attacked", "banner"
data class TargetingDef(val preferTags: Map<UnitTag, Double>)
data class AnimationSet(val idle: String, val move: String, val death: String, val flee: String,
                        val climb: String? = null, val swim: String? = null)  // null : comme au sol (engine.md §5.6)
data class AbilityDef(
    val id: String, val kind: String, val range: Double,
    val windupTicks: Int, val recoverTicks: Int, val cooldownTicks: Int,
    val damage: DamageDef?, val bonus: Map<UnitTag, Double>, val animation: String,
    val utility: UtilityDef, val params: KindParams,
    val heightRange: HeightRange = params.defaultHeightRange,
    val next: String? = null,                                     // id du coup qui suit (engine.md §11)
)
data class HeightRange(val up: Double, val down: Double)          // blocs, bornes incluses ; ARMS_LENGTH, UNLIMITED
data class DamageDef(val type: DamageType, val base: Double)
data class UtilityDef(val base: Double, val perExtraTarget: Double)
sealed interface KindParams {                                     // engine.md §5.3
    val defaultHeightRange: HeightRange                           // UNLIMITED pour RangedParams et TerrorParams
}
data object MeleeParams : KindParams
data class RangedParams(val projectileSpeed: Double) : KindParams
data class CleaveParams(val arcDegrees: Double, val maxTargets: Int, val knockback: KnockbackDef?) : KindParams
data class BlazeParams(val speed: Double, val width: Double, val knockback: KnockbackDef) : KindParams   // engine.md §6.6
data class ChargeParams(val minRange: Double, val speed: Double, val overrun: Double,
                        val runAnimation: String, val stopAnimation: String,
                        val knockback: KnockbackDef) : KindParams
data class TerrorParams(val fearTicks: Int) : KindParams       // seul kind sans dégâts : damage == null
data class KnockbackDef(val distance: Double, val height: Double, val ticks: Int)
data class ScenarioDef(val id: String, val arenaId: String, val seed: Long, val maxTicks: Int,
                       val armies: Map<Team, List<ArmyEntry>>,
                       val siege: SiegeDef? = null) {
    fun firstUnits(team: Team): List<ArmyEntry>                   // l'armée, et les guetteurs chez les rouges
    fun deployments(team: Team): List<ArmyEntry>                  // l'armée, puis ce qui arrive pendant la bataille
}
data class SiegeDef(val banner: String, val hero: HeroDef, val waves: List<WaveDef>,     // engine.md §11
                    val dwelling: DwellingDef? = null) {
    fun reinforcements(team: Team): List<ArmyEntry>
    companion object { val DEFENDERS = Team.BLUE; val ATTACKERS = Team.RED }
}
data class HeroDef(val unit: String, val at: PlaceDef, val respawnTicks: Int) { val entry: ArmyEntry }
data class WaveDef(val restTicks: Int, val army: List<ArmyEntry>)
data class DwellingDef(val hearth: String, val shards: Int,       // engine.md §12
                       val hiddenShards: List<PlaceDef>, val garrison: List<ArmyEntry>, val lurkers: List<ArmyEntry>,
                       val ruins: List<RuinDef>, val weapons: List<WeaponDef>, val altars: List<PlaceDef>)
data class RuinDef(val id: String, val at: PlaceDef, val terrain: List<TerrainZone>, val garrison: List<ArmyEntry>)
data class WeaponDef(val ability: String, val at: PlaceDef)
data class ArmyEntry(val unit: String, val atX: Double, val atZ: Double,
                     val count: Int, val rows: Int, val spacing: Double)
```

## C1b — Noyau interne (`fortlisa.battle.domain.core`)

C'est la frontière entre les streams A et B, écrite par J0.

```kotlin
package fortlisa.battle.domain.core

class UnitState(val id: Int, val team: Team, val def: UnitDef, var destination: PlaceDef? = null,
                val hero: Hero? = null, val isBanner: Boolean = false) {   // le joueur qui la contrôle ; ce que défend le siège (§11)
    // initialisées à la création du match (engine.md §4)
    var x: Double; var z: Double; var y: Double; var yaw: Double
    var footing: Footing; var elevation: Double           // engine.md §8, « Hauteur » ; hors du hash, `y` en découle
    var vx: Double; var vz: Double
    var hp: Double
    var state: UnitStateKind; var stateTicks: Int
    var behavior: BehaviorKind                            // changé par World.adopt
    var chosenBehavior: BehaviorKind                      // dernier choix dans la liste, repris après une fuite
    var attackerId: Int?                                  // premier ennemi à l'avoir frappée (engine.md §7)
    var targetId: Int?; var pendingAbility: Int?          // index dans def.abilities
    val cooldowns: IntArray
    var knockback: KnockbackMotion?
    var charge: ChargeMotion?                             // non null ssi CHARGING
    var fear: Fear?                                       // en fuite, ou KNOCKED_BACK avant de fuir
    val route: Route                                      // cases à suivre (engine.md §8) ; hors du hash
    val intent: MovementIntent                            // modifié sur place (pas d'allocation par tick)
    var animation: String; var animationStartTick: Int
    var killerId: Int?                                    // sourceId du coup qui a fait passer hp à ≤ 0
    val alive: Boolean get() = hp > 0.0
    var isAlerted: Boolean                                // perçoit toute l'arène (engine.md §5.2)
    val limitedPerception: PerceptionDef?                 // null si elle perçoit toute l'arène
    var markedTicks: Int; var slowedTicks: Int            // afflictions, 0 sans (engine.md §12)
    val speed: Double                                     // def.speed, réduite si ralentie
    var isAtALadder: Boolean                              // son centre est dans la case d'une échelle
    var isInWater: Boolean                                // elle nage
    val height: Double                                    // elevation + altitude
    val waitsInRange: Boolean                             // ENGAGE, à portée de sa cible, entre deux coups
    fun isLevelWith(other: UnitState): Boolean            // à la même hauteur
    fun pushes(other: UnitState): Boolean                 // séparation et collisions
    val isFearless: Boolean                               // héros ou bannière
}
data class KnockbackMotion(val dirX: Double, val dirZ: Double, val perTick: Double,
                           val height: Double, val totalTicks: Int, var elapsed: Int,
                           val isFreeze: Boolean = false)                    // gelée : rien d'autre ne la projette (§12)
/** Un feu (engine.md §6.6). */
class Blaze(val owner: UnitState, val ability: Int, var x: Double, var z: Double, val dirX: Double, val dirZ: Double) {
    val footing: Footing; var run: Double; val hitIds: MutableList<Int>
}
class ChargeMotion(val dirX: Double, val dirZ: Double, val perTick: Double, val totalTicks: Int) {
    var elapsed: Int; val hitIds: MutableList<Int>
}
class Fear(val sourceId: Int, var x: Double, var z: Double, var ticksRemaining: Int)
/** Produit par A (phase 3 ; phase 4 pour une fuite qui commence), consommé par B (phase 6). Un par unité, modifié sur place. */
class MovementIntent(var mode: Mode = Mode.HOLD, var targetX: Double = 0.0, var targetZ: Double = 0.0,
                     var targetRadius: Double = 0.0, var stopDistance: Double = 0.0,
                     var facesTarget: Boolean = false) {                       // engine.md §8, étape 3
    enum class Mode { HOLD, SEPARATE_ONLY, APPROACH, FLEE }
    var climb: Footing?                                   // où monter ou descendre par l'échelle visée ; null sinon
    fun hold() { mode = Mode.HOLD }
    val givesWayAtALadder: Boolean                        // SEPARATE_ONLY pour un allié prioritaire vers une échelle
    fun separateOnly(atALadder: Boolean = false)          // tous les autres modes le remettent à false
    fun flee(x: Double, z: Double) { mode = Mode.FLEE; targetX = x; targetZ = z }   // à l'opposé de (x, z)
    fun approach(x: Double, z: Double, radius: Double, stop: Double, facesTarget: Boolean = false) {
        mode = Mode.APPROACH; targetX = x; targetZ = z; targetRadius = radius; stopDistance = stop
        this.facesTarget = facesTarget }
}
class Projectile(val id: Int, val ownerId: Int, val ownerTeam: Team, val ownerDef: UnitDef,   // survit au retrait du tireur
                 val targetId: Int, val abilityIndex: Int,
                 var x: Double, var y: Double, var z: Double, var ticksRemaining: Int)

interface SpatialQuery {
    /** Unités vivantes dont le centre est à < radius de (x, z), triées par id. L'appelant ajoute sa marge
     *  (rayons des cibles, au plus 3.0) pour ne rien manquer d'une portée bord à bord testée avec ≤.
     *  Renvoie un tampon réutilisé à l'appel suivant : l'appelant ne le conserve pas. */
    fun near(x: Double, z: Double, radius: Double): List<UnitState>
}
interface DebugCollector {
    fun decision(trace: DecisionTrace)
    fun steering(trace: SteeringTrace)
}

class World(
    val definition: MatchDefinition,
    val units: MutableList<UnitState>,          // triée par id
    val projectiles: MutableList<Projectile>,   // triée par id
    nav: Navigation,                            // fortlisa.battle.domain.nav (signatures ci-dessous, corps : B)
    var spatial: SpatialQuery,
    val rng: Rng,                               // fortlisa.battle.domain.random
    val events: MutableList<BattleEvent>,       // vidée en phase 0
    val debug: DebugCollector?,                 // non nul ssi debug
    var tick: Int, var phase: MatchPhase, var battleStartTick: Int?,
    var result: MatchResult?,                   // posé par EndSystem (engine.md §9)
) {
    var arena: ArenaDef; private set            // celle de la définition, puis les ruines relevées (engine.md §12)
    var nav: Navigation; private set            // celle d'arena
    fun reshape(terrain: List<TerrainZone>)     // ajoute ces zones, refait nav, efface toutes les routes
    val blazes: MutableList<Blaze>              // ordre de lancement (engine.md §6.6)
    val siege: SiegeState?                      // non nul ssi le scénario est un siège
    val hasFlyingUnits: Boolean                 // parmi les unités déployées ou à venir
    fun unit(id: Int): UnitState?
    fun nextUnitId(): Int
    fun nextProjectileId(): Int
    /** Seule façon de changer d'état : celui où mène trigger (engine.md §5.5), stateTicks = 0, animation (§5.6),
     *  StateChanged. Un déclencheur illégal lève IllegalStateException. */
    fun fire(u: UnitState, trigger: UnitTrigger)
    /** Seule façon de changer de comportement : une unité en MOVING prend aussitôt le clip du nouveau (§5.6). */
    fun adopt(u: UnitState, behavior: BehaviorKind)
    /** Lance clip à ce tick, sauf s'il joue déjà. */
    fun switchClip(u: UnitState, clip: String)
}

/** Déclencheurs d'engine.md §5.5 : chacun mène à un seul état, et n'est légal que depuis certains. */
enum class UnitTrigger(val to: UnitStateKind, val from: List<UnitStateKind>) {
    MOVE, STAND_DOWN, START_ATTACK, STRIKE, START_CHARGE, END_CHARGE, INTERRUPT, KNOCK_BACK, DIE
}
/** L'état où mène trigger ; null s'il est illégal dans cet état. */
fun UnitStateKind.on(trigger: UnitTrigger): UnitStateKind?

fun interface TickSystem { fun run(world: World) }

/** Où en est un siège (engine.md §11) ; dans le hash, sauf orderedBy. */
class SiegeState(val def: SiegeDef) {
    var wavesSent: Int; var restTicks: Int?
    val heroes: MutableList<Hero>                         // dans l'ordre d'arrivée
    var order: ArmyOrder?; var orderedBy: Hero?; var orderPlace: PlaceDef?
    val dwelling: DwellingState?                          // non nul ssi le siège a une demeure
    fun heroOf(playerId: Int): Hero?
}
/** Où en est l'escorte (engine.md §12) ; dans le hash, sauf lastLurkerId, qui ne change plus. */
class DwellingState(val def: DwellingDef) {
    var isLightSet: Boolean
    var shards: Int; val shardsLeft: MutableList<PlaceDef>; val raisedRuins: MutableList<String>
    var lastLurkerId: Int                               // les rouges jusqu'à cet id ne sont pas d'une vague
}
/** Un joueur du siège, et ce qu'il demande à son unité. */
class Hero(val playerId: Int) {
    var unitId: Int?; var respawnTicks: Int               // null : tombé
    var x: Double; var z: Double; var elevation: Double; var yaw: Double
    var chained: Int?; var chainTicks: Int                // coup qui suit dans la chaîne, et temps restant pour le demander
    var strike: Int?                                      // coup ou compétence demandés, jusqu'à ce qu'ils partent
    var usesHands: Boolean; var weapon: Int?              // engine.md §12
    val gifts: MutableList<Gift>; var offer: List<Gift>
    fun abilityOf(strike: Int): Int                       // index dans def.abilities
}

/** Utilisée par Match, et par les tests qui dessinent leur propre grille. Applique engine.md §4 (validation comprise). */
object WorldFactory {
    fun create(definition: MatchDefinition, seed: Long, debug: Boolean,
               nav: Navigation = Navigation.of(definition.arena)): World
}
```

```kotlin
package fortlisa.battle.domain.nav      // signatures : J0 ; corps : B

data class Footing(val kind: Kind, val height: Double) {                        // engine.md §8, « Hauteur »
    enum class Kind { GROUND, LADDER, TOP }
    val isLadder: Boolean; val isTop: Boolean
    fun fits(cell: Footing): Boolean
    companion object { val GROUND: Footing; fun ladder(height: Double): Footing; fun top(height: Double): Footing }
}
data class NavCell(val walkable: Boolean, val floorY: Double, val cost: Int,     // cost : 10 au sol
                   val footing: Footing = Footing.GROUND,
                   val isDeep: Boolean = false)                          // qui s'y trouve nage
class NavGrid(val sizeX: Int, val sizeZ: Int, cells: Array<NavCell>) {   // index = j * sizeX + i
    fun cell(i: Int, j: Int): NavCell
    fun cellAt(x: Double, z: Double): NavCell
    fun footingAt(x: Double, z: Double): Footing                         // GROUND hors de la grille
    fun isValid(x: Double, z: Double, radius: Double, footing: Footing = footingAt(x, z)): Boolean   // engine.md §1, « Position valide »
    fun costAt(x: Double, z: Double): Double                             // 1 au sol
    fun isOpenGround(): Boolean                                          // rectangle de sol, sans obstacle
    companion object {
        fun of(arena: ArenaDef, crossings: Map<Terrain, Double> = emptyMap()): NavGrid                   // engine.md §8
        fun cellOf(arena: ArenaDef, i: Int, j: Int, crossings: Map<Terrain, Double>): NavCell
    }
}
class Goal {                                                                     // où un chemin doit mener
    fun set(x: Double, z: Double, arrivalDistance: Double): Goal                 // à toute hauteur
    fun between(lowest: Double, highest: Double): Goal                           // au sol ou sur un mur, bornes incluses
}
/** La grille et les chemins de chaque type d'unité (engine.md §8, « Chemin »). */
class Navigation(gridFor: (Map<Terrain, Double>) -> NavGrid) {
    fun pathsOf(unitDef: UnitDef): UnitPaths
    val goal: Goal                                                       // pour les questions posées à leads ; réutilisé
    companion object { fun of(arena: ArenaDef): Navigation }
}
/** Où tient un type d'unité, et par où il passe. */
class UnitPaths(val grid: NavGrid, radius: Double) {                            // footing : celui de l'unité
    val isOpen: Boolean                                                  // aucun obstacle : toujours tout droit
    fun isValid(x: Double, z: Double, footing: Footing = grid.restingFootingAt(x, z)): Boolean   // par défaut : ne grimpe pas
    fun isWayClear(fromX: Double, fromZ: Double, toX: Double, toZ: Double, footing: Footing): Boolean
    fun isGroundOnly(fromX: Double, fromZ: Double, toX: Double, toZ: Double, footing: Footing): Boolean
    fun leads(x: Double, z: Double, goal: Goal, footing: Footing): Boolean
    fun plan(route: Route, x: Double, z: Double, footing: Footing)
    fun follow(route: Route, x: Double, z: Double, stride: Double, footing: Footing)
    fun climbOf(route: Route): Footing?                                  // où monter ou descendre sur la prochaine case
    fun nextX(route: Route): Double
    fun nextZ(route: Route): Double
}
/** Où va une unité, et les cases qui y mènent ; modifiée sur place. */
class Route {
    val toX: Double; val toZ: Double; val arrivalDistance: Double
    val isActive: Boolean                                                // il reste une case à rejoindre
    val nextCell: Int; val hasFollowing: Boolean; val followingCell: Int; val lastCell: Int
    fun headTo(x: Double, z: Double, arrivalDistance: Double)
    fun clear(); fun add(cell: Int); fun pass()
}
```

**Systèmes**, créés par J0 sous forme de stubs (corps vide, sauf `EndSystem` qu'il implémente, pour que toute partie puisse finir), puis remplis par leur stream sans toucher `api` ni `core`. `Match` les instancie et les appelle dans cet ordre, et cet ordre est figé :

| Phase | Classe | Stream |
|---|---|---|
| 1 (fin) | `fortlisa.battle.domain.combat.SiegeSystem` | — (engine.md §11 et §12) |
| 2 | `fortlisa.battle.domain.spatial.SpatialSystem` | B |
| 3 | `fortlisa.battle.domain.combat.DecisionSystem` | A |
| 4 | `fortlisa.battle.domain.combat.AbilitySystem` | A |
| 5 | `fortlisa.battle.domain.combat.ProjectileSystem` | A |
| 6 | `fortlisa.battle.domain.movement.MovementSystem` | B |
| 7 | `fortlisa.battle.domain.combat.DeathSystem` | A |
| 8 | `fortlisa.battle.domain.combat.EndSystem` | **J0** (implémenté entièrement, engine.md §9) |

Les constantes de réglage vivent dans `fortlisa.battle.domain.tuning.Tuning`. Ce n'est pas un contrat : J0 le pré-remplit avec chaque constante d'[engine.md](engine.md).

## C3 — Trace

Schéma JSON `trace-v1.schema.json`, transcrit par J0 depuis [data-formats.md §Trace](data-formats.md#trace).

## C4 — Rendu (`fortlisa.apps.server.render`)

```kotlin
interface UnitRenderer {
    fun spawn(unit: UnitView, def: UnitDef)
    fun update(unit: UnitView)
    fun onEvent(event: BattleEvent)
    fun despawn(unitId: Int)
    fun clear()
}

/** target : l'unité visée par le projectile, prise dans le même TickOutput ; null si elle n'y figure pas. */
interface ProjectileRenderer {
    fun spawn(projectile: ProjectileView, target: UnitView?)
    fun update(projectile: ProjectileView, target: UnitView?)
    fun despawn(projectileId: Int)
    fun clear()
}
```

`RenderDriver(unitRenderer, projectileRenderer)` est la seule classe qui appelle un renderer. Pour chaque `TickOutput`, elle fait dans l'ordre :
1. `spawn` des nouvelles unités ;
2. `onEvent` pour chaque événement, dans l'ordre ;
3. `update` de chaque unité, par id ;
4. `despawn` des ids d'unité qui ont disparu de la sortie ;
5. `spawn` des nouveaux projectiles, par id ;
6. `update` de chaque projectile, par id ;
7. `despawn` des ids de projectile qui ont disparu de la sortie.

Un projectile est donc affiché tant qu'il figure dans `TickOutput.projectiles` : de son lancement à son impact ou à son expiration (engine.md §6.2). Celui qui touche dans le tick même de son lancement n'est jamais affiché. Au `despawn`, un renderer peut garder le projectile **3 ticks** de plus au plus, le temps que le client le montre arriver sur sa cible ; `clear()` retire aussi ceux-là. `RenderDriver.reset()` vide les ensembles d'ids affichés, puis appelle `clear()` sur le renderer d'unités, puis sur celui de projectiles. Le clip `hit` est joué par le renderer quand il reçoit `Damaged`, sauf pendant une course (`move`, `flee`, charge), où les jambes se figeraient alors que l'unité avance, et pendant une attaque d'une unité `large`, qui ne serait sinon presque jamais vue entière ; il l'est aussi sur `Frightened`, où il coupe l'attaque en cours avant la boucle `flee`. Une unité qui se met en marche (`move`, charge) coupe le clip unique encore en cours, `hit` ou fin d'attaque.

## C5 — Couche application (`fortlisa.battle.application`)

```kotlin
package fortlisa.battle.application.reader
interface ContentCatalog {                                   // implémenté par battle:infra-content
    fun scenarioIds(): List<String>                          // triée
    fun resolve(scenarioId: String): ResolvedScenario        // lève ContentException
}
data class ResolvedScenario(val definition: MatchDefinition, val fingerprints: Fingerprints)
data class Fingerprints(val arenaSha256: String, val scenarioSha256: String, val contentSha256: String)
class ContentException(val file: String, val key: String?, message: String) : RuntimeException(message)
interface ReplayReader { fun read(location: String): Replay }                  // battle:infra-trace

package fortlisa.battle.application.port
interface ReplayWriter { fun write(location: String, replay: Replay) }        // battle:infra-trace
interface TraceSink {                                                          // battle:infra-trace
    fun header(header: TraceHeader)
    fun tick(output: TickOutput)
    fun end(result: MatchResult, stats: Map<Team, TeamStats>)
    fun close()
}
data class TraceHeader(val engineVersion: String, val seed: Long, val scenarioId: String,
                       val scenarioSha256: String, val definition: MatchDefinition, val firstTick: Int)
data class TeamStats(val survivors: Int,        // unités vivantes à la fin
                     val damageDealt: Double,   // somme des Damaged.amount infligés par l'équipe (surplus compris)
                     val kills: Int)            // Died dont le killerId appartient à l'équipe

package fortlisa.battle.application.replay
data class Replay(val format: Int, val engineVersion: String, val seed: Long,
                  val arenaId: String, val fingerprints: Fingerprints, val scenarioId: String,
                  val commands: List<RecordedCommand>, val expected: Expected?)
data class RecordedCommand(val tick: Int, val command: Command)
data class Expected(val endTick: Int, val winner: Team?, val reason: EndReason,
                    val finalHash: Long, val hashes: Map<Int, Long>)            // ticks 0, 100, 200…

package fortlisa.battle.application.session
/** Seule façon, hors tests du domaine, de faire tourner un Match : utilisée par le CLI et le serveur. */
class MatchSession(scenario: ResolvedScenario, seed: Long, engineVersion: String,
                   debug: Boolean = false, trace: TraceSink? = null) {
    val match: MatchView                     // jamais l'agrégat lui-même
    fun startTrace(sink: TraceSink)          // en cours de partie : header.firstTick = tick + 1 ; appelle d'abord stopTrace() ; sans effet après ENDED
    fun stopTrace()                          // close() du sink actif, sans ligne `end` ; sans effet s'il n'y en a pas
    fun submit(command: Command)             // enregistrée avec le tick d'application (tick + 1)
    /** match.step() ; sink.tick(output) ; mémorise le hash des ticks multiples de 100 ;
     *  si la phase devient ENDED : sink.end(result, stats) puis sink.close().
     *  Les TeamStats sont accumulées depuis les événements, avec une table id → équipe (les unités retirées comptent). */
    fun step(): TickOutput
    fun toReplay(): Replay                   // expected rempli si phase == ENDED
}

package fortlisa.battle.application.usecase
/** Soumet StartBattle(0) avant le premier step() (enregistrée au tick 0), puis joue jusqu'à ENDED. */
class RunBattle(catalog: ContentCatalog, engineVersion: String) {
    operator fun invoke(scenarioId: String, seedOverride: Long?, trace: TraceSink?, debug: Boolean): BattleReport
}
class ReplayBattle(catalog: ContentCatalog, engineVersion: String) {
    operator fun invoke(replay: Replay, trace: TraceSink?, debug: Boolean): BattleReport
}
/** `expected == null` ⇒ IllegalArgumentException. Empreintes d'abord, dans l'ordre arena, scenario, content (la première différente est rapportée).
 *  Puis rejoue jusqu'à ENDED : le premier tick de `expected.hashes` non atteint ou différent ⇒ Diverged(tick, expected, actual = 0 si non atteint) ;
 *  sinon, si endTick ou finalHash diffère ⇒ Diverged(expected.endTick, expected.finalHash, hash obtenu à ce tick, ou 0 s'il n'a pas été atteint). */
class VerifyReplay(catalog: ContentCatalog, engineVersion: String) {
    operator fun invoke(replay: Replay): Verdict
}
/** Joue un replay pas à pas sur une session neuve : une commande enregistrée au tick t est soumise juste avant le step() qui produit t
 *  (engine.md §2). Commandes refusées par ReplayFormat ⇒ IllegalArgumentException. Utilisée par ReplayBattle, VerifyReplay et le serveur. */
class ReplayPlayback(replay: Replay, session: MatchSession) {
    val ended: Boolean                       // session.match.phase == ENDED
    fun step(): TickOutput                   // soumet les commandes du tick suivant, puis session.step()
}
/** Le verdict de VerifyReplay après les empreintes, construit tick par tick. observe(output) le renvoie dès qu'il est acquis
 *  (au premier hash attendu différent, sinon au tick ENDED), null avant ; on ne l'appelle plus ensuite. */
class VerdictAccumulator(expected: Expected) {
    fun observe(output: TickOutput): Verdict?
}
/** La première empreinte du replay qui diffère du contenu actuel, dans l'ordre arena, scenario, content ; null si toutes
 *  concordent. Utilisée par VerifyReplay avant de rejouer, et par le serveur avant /replay play. */
fun fingerprintMismatch(replay: Replay, scenario: ResolvedScenario): Verdict.FingerprintMismatch?
data class BattleReport(val result: MatchResult, val finalHash: Long, val replay: Replay)
sealed interface Verdict {
    data object Ok : Verdict
    data class FingerprintMismatch(val which: String) : Verdict   // "arena" | "scenario" | "content"
    data class Diverged(val tick: Int, val expected: Long, val actual: Long) : Verdict
    data class EngineVersionDiffers(val expected: String, val actual: String, val then: Verdict) : Verdict  // avertissement
}
```
