# Exclusions de PIT

`docs/test-strategy.md` §Mutation testing : toute exclusion est justifiée ici ou dans le fichier du module.

**Pour tous les modules** (dans `build-logic/src/main/kotlin/fortlisa.pitest.gradle.kts`) :
- `avoidCallsTo kotlin.jvm.internal` : les vérifications de nullité que le compilateur Kotlin insère (`Intrinsics.check…`). Les retirer ne change aucun comportement observable.
- `excludedMethods get*, component*, copy, copy$default, equals, hashCode, toString` : accesseurs de propriétés et membres générés des `data class`. `get*` couvre aussi les propriétés calculées (`UnitState.alive`) : leur logique se teste par un test de comportement nommé, comme `a unit is alive while its hp is above zero`. Les types de contrat (C1, C2) exposent des propriétés que les streams utiliseront ; muter leur valeur de retour ne teste aucune règle.

**Mutants équivalents connus** (ils survivent sans qu'aucun test puisse les tuer) :
- `NavGrid` : la multiplication dans le message de `require` du constructeur (seul le message change) ; la borne de la boucle de `blockedWithin` quand la boîte englobante ne contient que la case du centre, déjà testée praticable.
- `Match.applyCommands` : retirer `pending.clear()` ne change rien en J1, car la seule commande, `StartBattle`, est ignorée hors DEPLOY. Une deuxième commande rendra ce mutant tuable.

**Par module :** `<module>.txt` (par exemple `battle-application.txt`), un motif de classe par ligne, avec sa raison en commentaire après `#`.
