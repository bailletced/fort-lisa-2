# Fonctionnalités du contexte `battle`

Une ligne par page : lien, statut (`à écrire`, `spécifiée`, `implémentée`), puis le but en une phrase. Modèle : [_template.md](_template.md). Skill : `feature-doc`.

| Page | Statut | But |
|---|---|---|
| [`unit-lifecycle`](unit-lifecycle.md) | implémentée | Une unité naît, décide, attaque, meurt puis disparaît (stream A) |
| [`behavior`](behavior.md) | implémentée | Une unité attaque, évite, avance ou reste selon sa liste de priorités en YAML |
| [`melee-strike`](melee-strike.md) | implémentée | Un coup au corps à corps touche à l'impact s'il est à portée (stream A) |
| [`ranged-shot`](ranged-shot.md) | implémentée | Un tir lance un projectile guidé qui inflige ses dégâts à l'arrivée (stream A) |
| [`cleave-knockback`](cleave-knockback.md) | implémentée | Un coup en arc touche plusieurs ennemis et projette les survivants (stream A) |
| [`charge`](charge.md) | implémentée | Un cavalier lancé au galop renverse les ennemis sur son passage |
| [`terror-wave`](terror-wave.md) | implémentée | Une onde fait fuir les ennemis proches, visiblement paniqués |
| [`blaze`](blaze.md) | implémentée | Le héros envoie un feu qui court au sol et renverse ce qu'il atteint |
| [`traversal`](traversal.md) | implémentée | Selon son YAML, une unité grimpe, nage, vole, contourne ou renonce |
| [`movement`](movement.md) | implémentée | Les unités approchent, se séparent et ne se chevauchent pas (stream B) |
| [`siege`](siege.md) | implémentée | Un joueur combat et commande pour défendre sa bannière contre des vagues |
| [`dwelling`](dwelling.md) | implémentée | Suivre et garder une nuée de feu jusqu'au foyer d'une salle, relever des ruines, recevoir des dons, tenir |
