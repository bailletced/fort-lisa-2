# 0022 — Injection de dépendances : Koin, dans les apps seulement

**Statut :** Proposée (2026-12-24).

## Contexte
Les deux points d'entrée assemblent l'application à la main. Le CLI construit dans chaque commande `YamlContentCatalog`, `JsonlTraceSink`, `JsonReplayReader`/`Writer` et les cas d'utilisation ; le serveur construit dans `Main` et `FortLisaServer` le catalogue, les fichiers de trace, le lecteur de replay, l'instance, les renderers, `MatchRunner` et les commandes de joueur. Ce câblage grossit à chaque stream (G a ajouté WSEE, J2 ajoutera le placement) et s'éparpille : remplacer un adaptateur oblige à retrouver chaque construction.

Contraintes : Kotlin/JVM pur ([ADR 0003](0003-kotlin-jvm-pur.md)), pas d'Android ; le domaine reste pur et déterministe ([ADR 0001](0001-moteur-souverain.md), engine.md §3.2) ; analyse statique sans exception ([ADR 0019](0019-analyse-statique.md)) ; les tests utilisent des faux construits à la main, pas de bibliothèque de mocks ([test-strategy.md](../test-strategy.md#doublures)).

## Décision
- **Koin** (`io.insert-koin:koin-core`, 4.2.2, dernière version stable au 2026-12-24 ; compilée avec Kotlin 2.3, lue sans souci par Kotlin 2.4.21) : un DSL Kotlin (`module { single { … } }`), ni génération de code, ni processeur d'annotations, ni balayage du classpath.
- **Seules les racines de composition l'utilisent** : `:apps:cli` et `:apps:server`. `battle/domain`, `battle/application` et les modules `infra-*` n'en dépendent pas et ne l'importent pas ; les apps construisent les adaptateurs dans leurs modules Koin. Une règle Konsist interdit `org.koin` hors de `apps/`.
- **Pas de localisateur de services** : les classes gardent l'injection par constructeur avec des paramètres ordinaires. `koinApplication { … }.koin.get()` n'apparaît que dans les deux `main` et dans les tests qui construisent le graphe (`CliTest`, `ServerHarness`, `CliModuleTest`, `ServerModulesTest`) ; `get()` seulement dans les définitions des modules. Ni `KoinComponent`, ni `by inject()`.
- **Ce qui dépend d'une valeur connue à l'exécution n'est pas une définition Koin** : la racine `--data` du CLI et le fichier `--trace` ne sont connus qu'une fois la ligne de commande lue. Les commandes reçoivent une fonction qui construit l'objet (`::runBattleOn` : `RunBattle(YamlContentCatalog(dataRoot), …)`, `::JsonlTraceSink`) ; Koin ne garde que les objets sans paramètre et les commandes.
- **Qualificatifs** : seul le serveur en a, `engineVersion` et `hasModel`. Koin distingue les définitions par leur classe : il ne sait pas séparer un `String` d'un autre, ni un `(UnitDef) -> Boolean` d'une autre fonction. Ce sont aussi les valeurs que les tests changent. Le CLI passe la version du moteur directement.
- Chaque app déclare ses propres modules ; aucun module partagé entre apps. Un module est une fonction (`cliModule(…)`, `serverModule()`, `localServerModule(…)`), pas un `val` : un module Koin garde les instances de ses `single`, et un module partagé par deux `koinApplication` (deux tests) leur donnerait les mêmes objets.
- Chaque app a un test de câblage qui construit son graphe réel avec `koinApplication { modules(…) }` et en résout chaque racine : une définition manquante fait échouer les tests. Celui du CLI (`CliModuleTest`) tourne dans `check` ; celui du serveur (`ServerModulesTest`) a besoin d'un processus Minestom, il tourne donc dans `:apps:server:integrationTest` ([test-strategy.md](../test-strategy.md#niveaux), Integration/Server), lancé par la CI sur chaque PR. `koin-test` n'est pas nécessaire : sa `verify()` statique ignore les qualificatifs.

## Conséquences
- Changer un adaptateur ou ajouter une dépendance se fait à un seul endroit, le module Koin de l'app.
- Les tests unitaires n'ont pas besoin de Koin : ils construisent les classes avec des faux, comme avant.
- Koin résout à l'exécution, pas à la compilation : une définition manquante, un type ou un qualificatif mal écrit (`get<String>(ENGINE_VERSION_QUALIFIER)`) n'apparaît qu'au lancement. D'où les tests de câblage obligatoires.
- Aucune redéfinition : chaque `koinApplication` appelle `allowOverride(false)`, et Koin refuse une définition déclarée deux fois. Ce qui change entre `main` et les tests est passé en paramètre (`localServerModule(process, dataRoot, modelsDir, …)`) ou fourni par un module de test à la place de `localServerModule`.
- Une dépendance de plus dans les apps : `koin-core`, et `stately-concurrency` en transitif.

## Alternatives écartées
- **Racine de composition écrite à la main, une par app** (l'existant, regroupé dans `main`) : vérifiée par le compilateur, sans dépendance, c'est l'alternative sérieuse. Koin quand même : l'humain a demandé un framework d'injection ; le graphe grossit dès J2 (placement, joueurs, plusieurs instances) ; Koin donne un seul mécanisme de portée (`single`, `factory`) au lieu de durées de vie gérées à la main. Le prix, la vérification à l'exécution, est payé par les tests de câblage.
- **Koin Annotations (KSP)** : vérifie le graphe à la compilation, et les définitions pourraient rester dans des classes `@Module` des apps. Écarté pour le processeur KSP, qui suit les versions de Kotlin avec retard, et pour le coût de build en plus.
- **Dagger / Hilt** : processeur d'annotations (kapt ou KSP) en plus dans le build, et Hilt est fait pour Android.
- **kotlin-inject** : vérifie le graphe à la compilation, mais demande KSP et un écosystème plus petit ; le gain ne vaut pas un processeur de plus pour deux racines de composition.
- **Spring (contexte ou Boot)** : bien trop lourd pour un CLI et un serveur Minestom ; réflexion, balayage du classpath, démarrage lent.
