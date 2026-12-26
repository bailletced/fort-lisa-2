# Exclusions de PIT

`docs/test-strategy.md` §Mutation testing : toute exclusion est justifiée ici ou dans le fichier du module.

**Pour tous les modules** (dans `build-logic/src/main/kotlin/fortlisa.pitest.gradle.kts`) :
- `avoidCallsTo kotlin.jvm.internal` : les vérifications de nullité que le compilateur Kotlin insère (`Intrinsics.check…`). Les retirer ne change aucun comportement observable.
- `excludedMethods get*, component*, copy, copy$default, equals, hashCode, toString` : accesseurs de propriétés et membres générés des `data class`. `get*` couvre aussi les propriétés calculées (`UnitState.alive`) : leur logique se teste par un test de comportement nommé, comme `a unit is alive while its hp is above zero`. Les types de contrat (C1, C2) exposent des propriétés que les streams utiliseront ; muter leur valeur de retour ne teste aucune règle.

**Mutants équivalents connus** (ils survivent sans qu'aucun test puisse les tuer) :
- `NavGrid` : la multiplication dans le message de `require` du constructeur. Seul le texte du message change, et il n'est volontairement pas vérifié.
- Tampons réutilisés (`UniformGrid.rebuild`, `GridSpatialQuery.rebuild`, `Photo.take`, `Collisions.run`) : `size < count` → `size <= count` réalloue un tampon de plus, sans rien changer d'autre.
- Raccourcis qui ne changent que la vitesse (stream B). Raison commune : la grille et la clearance ne font qu'éviter du travail, et le résultat exact est recalculé derrière ; une mutation qui les rend plus grossiers ne change donc aucune réponse.
  - `UniformGrid` : `sizeX / CELL_SIZE` → `sizeX * CELL_SIZE` et `sizeZ / CELL_SIZE` → `sizeZ * CELL_SIZE` (des colonnes ou des lignes vides en plus).
  - `NavGrid`, clearance interne sous-estimée, qui renvoie `isValid` vers le parcours des carrés : négation du filtre des cases bloquées ; négation du choix entre `exactClearance` et 0 ; `index % sizeX` → `index * sizeX` et `index / sizeX` → `index * sizeX` (distance négative) ; `exactClearance` qui renvoie 0 ; `<=` → `<` dans le raccourci de `isValid`.
  - `TargetChoice` : négation et borne de `reach > NEARBY_REACH`, négation de `best == null` (sans cible, le score à battre est infini : tout est lu de toute façon) ; lire toutes les unités ou les seules proches donne la même cible ; `enemy.id < bestId` → `<=` ne peut pas jouer, seule la meilleure cible elle-même ayant cet id.
- Égalités exactes sans effet : `dist >= reach` → `>` dans la séparation et `dist >= ri + rj` → `>` dans les collisions ajoutent une poussée multipliée par 0 ; `u.id > ally.id` → `>=` ne peut pas jouer, une unité n'étant jamais sa propre alliée ; `magnitude > speed` → `>=` et `> YAW_EPSILON` → `>=` ne diffèrent qu'à l'égalité exacte d'un double calculé ; `/ ARRIVE_ZONE` → `* ARRIVE_ZONE` tant qu'`ARRIVE_ZONE` vaut 1.
- Siège (engine.md §11) :
  - `intent.hold()` retiré dans `HeroControl.steer` (héros projeté) et `updateIntent` (bannière) : le premier se déplace par sa projection, la seconde n'a jamais d'autre intent que `HOLD`, sa valeur de départ.
  - `HeroControl`, `isInSameCell` toujours vrai : `Climbing` vérifie déjà que l'unité est dans la case visée.
  - `SiegeSystem.awaitWave` : négation de `isRestStarting`, hors d'une demeure ; soigner pendant le repos ou à son début revient au même, puisqu'il ne reste aucun assaillant.
  - `SiegeSystem.appear` : retirer `elevation`, qui ne sert que sur une échelle : un héros n'y revient pas, et le `MoveHero` qui l'y mène donne aussi l'élévation.
- Demeure (engine.md §12) :
  - valeur `Unit` des lambdas de `Hands.kt` et `Ruins.kt` remplacée par `null`, et `throwCountOverflow` retiré : code du compilateur, sans effet.
  - `HandGesture.reaches`, `isFollowed`, `move` : ne diffèrent qu'à l'égalité exacte d'une distance calculée.
  - `BlazeSystem.isReached`, `leapLightning`, `raiseAlarm` : les bornes ne diffèrent qu'à l'égalité exacte d'une distance calculée.
  - `BlazeKind.usable` et `accepts` : le premier n'est jamais lu, un héros frappe sans choisir de capacité ; le second est gardé par la lecture du YAML.
  - `recoverFromAfflictions` : `> 0` → `>= 0` laisse les compteurs à −1, qui se lit partout comme 0 ; seul le hash d'état le voit, et ce sont les goldens qui le gardent.
  - `SiegeSystem.bringBack`, `usesHands` : un héros tombé n'accepte pas `Interact`, et une demande acceptée est consommée à la fin de la même phase ; il est déjà faux.
  - `StateHash.mixDwelling`, `if (…) 1 else 0` : inverser les deux valeurs distingue autant les états ; le codage est gardé par le golden `first-dwelling`.

**Par module :** `<module>.txt` (par exemple `battle-application.txt`), un motif de classe par ligne, avec sa raison en commentaire après `#`.
