# 0028 — Unités volantes : une altitude, et des tours que rien ne survole

**Statut :** Acceptée (2026-12-25). Complète l'[ADR 0025](0025-terrain-et-chemins.md).

## Contexte
On veut des unités en l'air qui cherchent leur chemin, comme celles qui grimpent ou nagent. Le moteur est à plat : une case n'a qu'un terrain, sans hauteur. Sans obstacle propre, une unité volante irait toujours tout droit.

## Décision
- **`altitude` dans le YAML fait voler l'unité.** Elle franchit sol, eau, échelles et murs au coût du sol. Elle n'a pas de `traversal` : les deux ensemble sont refusés au chargement.
- **Un cinquième terrain, `tower`,** que personne ne franchit. C'est le seul obstacle d'une unité volante, avec le bord de l'arène.
- **La même recherche de chemin sert à tous.** Voler ouvre d'autres terrains dans la grille, rien de plus.
- **Le sol et l'air sont deux hauteurs** pour les corps : pas de poussée, de séparation ni d'attente entre eux. Un vol au-dessus d'une échelle ne bloque pas ceux qui grimpent.
- **L'altitude ne sert qu'à l'affichage** et à la règle qui la veut au moins égale à la hauteur des murs. Elle n'entre dans aucune distance.

## Conséquences
- Les batailles existantes ne changent pas.
- Une épée atteint une unité volante, et inversement : portées et perception se mesurent à plat. Dire quelle capacité touche l'air est une question d'équilibrage, à trancher à part.
- Un cadavre tombe d'un coup sur ce que l'unité survolait : sol, dessus d'un mur ou eau.
- `avoid` et la fuite vont droit devant, en l'air aussi.

## Alternatives écartées
- **`wall` dans `traversal` :** pas de nouvelle clé, mais rien ne dirait que l'unité vole, et elle pousserait celles du sol.
- **Hauteur réelle par case, comparée à l'altitude :** plus fin (survoler un mur bas, pas un haut), à reprendre avec les étages ; aujourd'hui, un terrain suffit.
- **Vol sans obstacle :** aucun chemin à trouver.
