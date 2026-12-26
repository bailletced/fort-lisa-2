# Demeure

> Contexte : battle · Statut : implémentée · Jalon : prototype ([ADR 0032](../../decisions/0032-demeure-lumiere-ruines-et-dons.md))

## But

Une salle d'un château endormi : une nuée de feu y mène un joueur, ou plusieurs, de nuit, jusqu'au foyer ; ils la gardent en chemin, puis tiennent contre trois assauts. Peu d'ennemis, mais dangereux, pour que chaque coup se voie et compte. Deux parties ne se ressemblent pas : trois ruines pour deux éclats, une arme à trouver, deux dons reçus sur trois. C'est un [siège](siege.md) qui commence par une escorte : tout ce que dit sa page vaut ici, sauf ce qui suit.

## Règles

Toutes sont dans engine.md §12, sauf mention contraire.

- La lumière est la bannière, et personne ne la porte. Elle va d'elle-même au foyer (`Lead`), attend les héros qui s'éloignent (`isFollowed`), s'arrête devant un ennemi, et peut être frappée à tout moment. Arrivée, elle ne bouge plus (`keepLight`).
- Son arrivée fait venir la garnison, donne les éclats, offre les premiers dons et lance le premier repos (`SiegeSystem`) : avant, aucune vague ne vient.
- Le coup de base est une chaîne de trois coups, dont seul le dernier projette (engine.md §11) ; la compétence est une vague de feu qui court au sol (`BlazeKind`, `BlazeSystem`, §6.6).
- Un ennemi qui frappe ou qu'on frappe alerte les siens (`raiseAlarm`, §5.2). `quencher` ne veut que la lumière et ne se retourne contre personne ; `brute` est inébranlable : il faut s'écarter de son coup.
- Une seule touche pour tout ce qui est à portée de main, dans un ordre fixe (`atHand`, `useHands`).
- Une ruine, relevée pour un éclat et pour de bon, ajoute du terrain (tous cherchent alors un autre chemin, `World.reshape`), des défenseurs, ou les deux. Elle ne se relève pas sur quelqu'un qu'elle enfermerait (`ruinAtHand`) ; aucun choix de ruines ne peut couper la route des vagues (`RuinsKeepTheWaysOpenRule`). Des éclats cachés en permettent plus que ceux que donne la lumière posée.
- Une arme trouvée remplace le coup de base par une autre capacité du héros, et reste là pour les autres joueurs (`weaponAtHand`, `Hero.abilityOf`).
- Les guetteurs, là dès le départ, ne comptent ni pour une vague ni pour la victoire (`hasLivingAttacker`).
- Une vague battue que suit une autre rend de l'éclat à la lumière et offre deux dons de plus ; la suivante attend que chacun ait choisi (`SiegeSystem`, `offerGifts`).
- Un don change tous les coups du héros, arme trouvée comprise, et ceux de tous les soldats (`hasGift`) : `COURAGE` (souffre moins, frappe plus fort, projette plus loin ; le dernier coup lance un feu, la compétence trois), `JUSTICE` (marque, et l'éclair saute d'un ennemi à l'autre, `arc`), `PATIENCE` (ralentit ; le dernier coup et le feu gèlent ; la lumière posée regagne de l'éclat). Voir `afflict`, `sufferingFactor`, `strikingFactor`, `pushFactor`.
- Une demeure mal formée est refusée au chargement (`DwellingsAreCompleteRule`, `RuinsStayInsideTheBorderRule`, `WeaponsAreAbilitiesOfTheHeroRule`).
- Non traité : les autres salles, le boss, les autres dons. Le visualiseur ne montre pas les ruines relevées. Le visualiseur ne montre pas les feux. Toute arme trouvée a l'aspect d'une lance.

## Contrat observable

- Événements, aussi dans la trace : `Interacted` quand les mains ont fait quelque chose, `Afflicted` pour ce qu'un don laisse sur un ennemi. Vue : `SiegeView.dwelling`, `SiegeView.blazes`, et `atHand`, `weapon`, `gifts`, `offer` de `HeroView`.
- YAML : `siege.dwelling`, le comportement `lead`, la condition `banner`, `perception.alarm`, `steady`, le kind `blaze`, `next`, et le lieu `door` d'une arène (data-formats.md §Scénario, §Arène).
- Gestes, en plus ou à la place de ceux du siège :

| Geste | Effet |
|---|---|
| F, avec quelque chose à portée de main | `Interact` : ce qu'annonce la ligne au-dessus des objets |
| Clic droit, ou F sans rien à portée | la vague de feu |

- À l'écran : ce que F ferait (vert, ou rouge avec la raison du refus), sinon le but du moment, puis les éclats et les dons reçus à la place de l'ordre en cours ; le nom du foyer se lit de loin, à travers les murs, tant que la lumière n'y est pas ; un ennemi marqué porte de l'or, un ralenti de la neige, un gelé est pris dans la glace, un éclair relie ceux qu'il traverse ; un feu a la couleur du dernier don reçu. La bataille finie, tous se tiennent au repos. La nuit règne, sauf autour de la lumière, puis dans toute la salle une fois arrivée. À la victoire, la porte, dont le nom se lit de loin, s'ouvre sur une petite chambre close.

## Points d'entrée

| Rôle | Classe |
|---|---|
| Déroulement | `SiegeSystem`, `DwellingState` |
| Lumière, mains, ruines, dons | `keepLight`, `useHands`, `ruinAtHand`, `offerGifts`, chacune dans son fichier de `combat` |
| Gestes | `SiegeControls` |
| Lecture du YAML | `DwellingYaml` |
| Ce que le joueur voit | `DwellingStage`, `DwellingSights`, `OfferedGifts`, `DwellingLights`, `Fires`, `Afflictions`, `NextDoor`, `HeroHands` |
| Ce que le joueur lit | `DwellingWords`, `SiegeHud` |
| Blocs d'une ruine | `ArenaStage` |
| Données | scénario et arène `first-dwelling` |

## Tests de référence

- Unit/Domain : `LightTest`, `HandsTest`, `GiftTest`, `HeroSkillsTest`, `AlarmTest`, `MatchDefinitionRulesTest`.
- Integration/Server : `PlayedDwellingTest`, `AfflictionsTest`.
- Acceptance : le golden `first-dwelling`, où la lumière va seule au foyer et la salle tombe sans héros.

## Décisions

- La lumière guide au lieu d'être portée : la première version, où un joueur la portait, a été jouée et abandonnée (ADR 0032).
- Un don se voit à chaque coup : un pourcentage seul est passé inaperçu.
- Les choix se font sur place, en marchant vers une ruine ou un autel : ni menu, ni vue de dessus.
- Rien d'important ne passe par le son seul.
