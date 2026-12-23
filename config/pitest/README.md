# Exclusions de PIT

`docs/test-strategy.md` §Mutation testing : toute exclusion est justifiée ici ou dans le fichier du module.

**Pour tous les modules** (dans `build-logic/src/main/kotlin/fortlisa.pitest.gradle.kts`) :
- `avoidCallsTo kotlin.jvm.internal` : les vérifications de nullité que le compilateur Kotlin insère (`Intrinsics.check…`). Les retirer ne change aucun comportement observable.
- `excludedMethods get*, component*, copy, copy$default, equals, hashCode, toString` : accesseurs de propriétés et membres générés des `data class`. Les types de contrat (C1, C2) exposent des propriétés que les streams utiliseront ; muter leur valeur de retour ne teste aucune règle.

**Par module :** `<module>.txt` (par exemple `battle-application.txt`), un motif de classe par ligne, avec sa raison en commentaire après `#`.
