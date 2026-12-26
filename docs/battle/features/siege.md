# Siège

> Contexte : battle · Statut : implémentée · Jalon : prototype ([ADR 0031](../../decisions/0031-siege-heros-et-ordres.md))

## But

Un joueur, ou plusieurs, défend une bannière contre des vagues d'assaillants : il se bat lui-même, à la première personne, et commande la garnison. Il doit faire les deux : sans lui, le château tombe à la deuxième vague. Le prototype dit si on a envie d'y rejouer.

## Règles

- Une vague part après un repos, qui commence au début de la bataille, puis à la mort du dernier assaillant ; une vague battue soigne les héros vivants (`SiegeSystem`, engine.md §11).
- La bannière tombée, le siège est perdu ; plus d'assaillant ni de vague, il est gagné ; à `maxTicks`, égalité (`EndSystem`, engine.md §9). Rien ne déplace la bannière, pas même ses alliés (`Collisions`, `UnitState`).
- Un héros est une unité du moteur : il suit son joueur à sa vitesse, par un chemin possible, et frappe devant lui (`DecisionSystem`, engine.md §11). Il traverse ses alliés et ne connaît pas la peur (`UnitState`) ; les ennemis l'arrêtent. Tombé, il revient après un délai, avec une unité neuve (`SiegeSystem`).
- Une unité qui a `obey` dans son YAML suit le dernier ordre donné, qui que soit son auteur, à la priorité de cette ligne : un `guard` obéit, un `warden` reste sur son mur (`BehaviorChoice`, engine.md §11). « À moi » et « tenez ici » font venir sans combattre en chemin, puis l'unité arrivée suit le reste de sa liste et se bat de nouveau ; « à l'assaut » attaque qui l'unité perçoit.
- Un siège a une seule bannière (`SiegesDefendOneBannerRule`) et son héros a au moins deux capacités (`HeroesHaveTwoAbilitiesRule`) ; ses vagues et son héros sont contrôlés comme une armée (`UnitsDeployInsideTheirZoneRule`, `ScenarioUnitsExistRule`, engine.md §4).
- **Joueur et héros restent ensemble** (`HeroBody`) : le joueur marche librement, le héros le suit ; trop loin et trop longtemps, le joueur est ramené sur son héros. Un recul du héros pousse aussi le joueur.
- Des barrières invisibles bordent le haut des murs, sauf aux échelles (`Parapets`) : le moteur ne laisse personne en tomber.
- Pendant un replay, personne ne joue : les présents regardent, et le corps des héros se voit (`PlayedHeroRenderer`).
- Non traité : le joueur tombé ne commande plus ; la molette passe par les touches d'ordre et en donne donc un.

## Contrat observable

- Événements : `UnitSpawned` à chaque arrivée, `AttackStarted` sans cible pour un héros, `MatchEnded` de raison `OBJECTIVE` (perdu), `ELIMINATION` (gagné) ou `TIMEOUT`.
- YAML : `siege` d'un scénario, `obey` dans la liste d'une unité (data-formats.md §Le siège). Trace et replay : les commandes avec leurs arguments.
- Tout joueur présent participe (`JoinSiege`) ; s'il se déconnecte, son héros disparaît (`LeaveSiege`). Le journal du serveur note chaque départ donné à la cloche, et si ce siège a déjà été lancé (« again »). Ses gestes :

| Geste | Effet |
|---|---|
| Se déplacer, regarder | `MoveHero` |
| Clic gauche | `HeroStrike`, le coup de base |
| Clic droit, ou F | `HeroStrike`, l'onde de choc |
| Touches 2, 3, 4 | `OrderArmy` : à moi, tenez ici, à l'assaut ; l'épée reste en main |
| Touche 9, puis clic droit (cloche) | `StartBattle` ; après la fin, un nouveau siège qui commence aussitôt ; sans effet pendant la bataille (`/battle reset` pour abandonner) |

- À l'écran : la vie du héros dans les cœurs, celle de la bannière en haut, puis la vague, les ennemis restants, l'ordre et la recharge au-dessus des objets.

## Points d'entrée

| Rôle | Classe |
|---|---|
| Vagues, retour des héros | `SiegeSystem` |
| État et définition | `SiegeState`, `SiegeDef` |
| Conduite du héros, ordres | `DecisionSystem`, `BehaviorChoice` |
| Fin du siège | `EndSystem` |
| Gestes du joueur | `SiegeControls` |
| Ce que le joueur voit | `SiegeStage`, `SiegeHud`, `HeroBlows` |
| Joueur et héros ensemble | `HeroBody` |
| Équipement | `HeroOutfit` |
| Données | scénario et arène `last-keep` |

## Tests de référence

- Unit/Domain : `WaveTest`, `HeroTest`, `ArmyOrderTest`.
- Integration/Server : `PlayedSiegeTest`, `PlayedHeroRendererTest`.
- Acceptance : le golden `last-keep`, où le château tombe sans héros.

## Décisions

- Le joueur marche devant son héros au lieu d'attendre le serveur : aucune latence dans les déplacements, au prix d'un retour en arrière quand la foule retient le héros.
- Les ordres partent d'une seule touche, sans menu : on commande au milieu d'un combat.
- Une cloche en main plutôt qu'une commande : on relance d'un geste.
