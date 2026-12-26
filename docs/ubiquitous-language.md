# Langage du domaine

Le code nomme chaque concept comme ici : classes, propriétés, événements, clés YAML, commandes. Un concept absent de cette page s'y ajoute **avant** d'être nommé dans le code. La colonne « Dans le code » donne le nom anglais à utiliser.

## Bataille (`battle`)

| Terme | Dans le code | Définition | À éviter |
|---|---|---|---|
| Partie | `Match` | Agrégat racine : une bataille entre deux armées, de sa création à sa fin | `Game`, `Battle` (comme classe) |
| Phase | `MatchPhase` | `DEPLOY` (avant le lancement), `BATTLE`, `ENDED` | `Status` |
| Équipe | `Team` | `RED` ou `BLUE` | `Side`, `Faction` (réservé à l'univers, J6) |
| Armée | `armies` | Unités d'une équipe, décrites par des entrées de scénario | `Squad` |
| Unité | `UnitState` (état), `UnitView` (vue publiée), `UnitDef` (type) | Combattant autonome, représenté par un cercle | `Mob`, `Entity`, `Creature` |
| Type d'unité | `UnitDef`, `type` | `footman`, `archer`, `pikeman`, `troll` au J1 ; `dread_rider` ensuite | `Class`, `Kind` (réservé aux capacités) |
| Tag | `UnitTag` | Catégorie utilisée par les bonus et le ciblage : `INFANTRY`, `RANGED`, `LARGE` | `Category` |
| État d'unité | `UnitStateKind` | Où en est l'action, jamais pourquoi : `IDLE`, `MOVING`, `WINDUP`, `RECOVER`, `KNOCKED_BACK`, `CHARGING`, `DEAD` | `Status` |
| Comportement | `BehaviorKind`, `behavior`, `World.adopt` | Ce que l'unité veut : `ENGAGE` (combattre), `AVOID` (s'éloigner d'un ennemi, par choix), `ADVANCE` (aller à un lieu), `HOLD` (rester), `FLEE` (fuir, forcée par la peur) | `Goal`, `Strategy`, `Mode` |
| Déclencheur | `UnitTrigger`, `World.fire` | Ce qui fait changer une unité d'état : `MOVE`, `STAND_DOWN`, `START_ATTACK`, `STRIKE`, `START_CHARGE`, `END_CHARGE`, `INTERRUPT`, `KNOCK_BACK`, `DIE`. `STRIKE` est la fin du windup, que le coup porte ou non. `MOVE` : l'unité se met en route d'elle-même ; `INTERRUPT` : la peur coupe l'action en cours | `Event` (réservé à `BattleEvent`), `Action` |
| Vivant | `alive` | `hp > 0` | — |
| Siège | `SiegeDef`, `SiegeState`, `SiegeView` | Scénario où les bleus (`DEFENDERS`) défendent leur bannière contre des vagues rouges (`ATTACKERS`) ([ADR 0031](decisions/0031-siege-heros-et-ordres.md)) | `Raid`, `Horde mode` |
| Vague | `WaveDef`, `wave` | Assaillants qui arrivent ensemble, un repos (`restTicks`) après la mort des précédents. Les renforts (`reinforcements`) sont tout ce qui arrive ensuite : vagues, héros et garnisons ; les déploiements (`deployments`), les armées du départ, les guetteurs et les renforts | `Round`, `Level` |
| Bannière | `banner` | Unité dont la perte fait perdre le siège | `Keep`, `Core`, `Nexus` |
| Héros | `Hero`, `HeroDef`, `HeroView` | Unité pilotée par un joueur ; tombée, elle revient après `respawnTicks`. L'unité est l'`UnitState` ; `Hero` est la part du joueur : le lieu et le regard voulus, le coup demandé | `Avatar`, `Champion` (c'est un type d'unité) |
| Coup de héros | `HeroStrike` | Commande, dans la direction du regard : le coup de base (`HeroStrike.BLOW`), qu'une arme trouvée remplace, ou la compétence (`HeroStrike.SKILL`) | `Click` |
| Chaîne (de coups) | `next`, `chained`, `isFinisher` | Suite de coups de base qu'un héros donne sans s'arrêter ; le dernier (`finisher`) est le plus fort | `Combo` |
| Feu | `Blaze`, `blaze`, `BlazeSystem`, `BlazeView` | Flammes qui courent droit au sol et frappent une fois qui elles franchissent | `Projectile` (vise une unité) ; `Wave` seul, qui est une vague d'assaut : la compétence du héros s'appelle « vague de feu » (`fire_wave`), jamais « vague » |
| Inébranlable | `isSteady`, `steady` | Qu'aucun coup ne projette ni n'interrompt | `Boss`, `Immune` |
| Alerte | `alarm`, `raiseAlarm`, `isAlerted` | Une unité qui frappe ou qu'on frappe réveille ses alliés proches, qui perçoivent alors toute l'arène | `Aggro` |
| Ordre | `ArmyOrder`, `OrderArmy`, `obey` | Ce que le héros commande à l'armée : `RALLY` (à moi), `STAND` (tenez ici), `ASSAULT` (à l'assaut) | `Stance`, `Command` (réservé aux entrées du moteur) |
| Demeure | `DwellingDef`, `DwellingState`, `DwellingView` | Salle où un siège commence par une escorte : la lumière à suivre et à garder jusqu'au foyer, puis les assauts ([ADR 0032](decisions/0032-demeure-lumiere-ruines-et-dons.md)) | `Room`, `Level`, `Stage` |
| Lumière | `light` | La bannière d'une demeure, colonne de fumée et de feu qui mène ses héros au foyer (`Lead`, `isFollowed`) et que personne ne porte. Ses points de vie sont son éclat | `Torch`, `Relic`, `Flag` |
| Foyer | `hearth` | Le lieu où la lumière se pose | `Goal`, `Beacon` |
| Porte suivante | `door`, `NextDoor` | Le lieu où la salle s'ouvre sur la suivante, une fois tenue | `Exit`, `Portal` |
| Mains | `Interact`, `Interacted`, `HandAction`, `atHand`, `HandGesture`, `useHands`, `usesHands` | Ce qu'un héros fait de ce qui est à sa portée ; une seule touche, une seule commande | `UseItem`, `Click` |
| Ruine | `RuinDef`, `raisedRuins` | Partie du château qu'un éclat relève : du terrain, des défenseurs, ou les deux | `Building`, `Upgrade` |
| Éclat | `shards`, `hiddenShards` | Ce que coûte une ruine ; commun à l'équipe | `Gold`, `Coin` |
| Don | `Gift`, `gifts`, `offer` | `COURAGE`, `JUSTICE` ou `PATIENCE` : change tous les coups du héros qui l'a choisi et de ses soldats ; reçu avant une vague, sur un des deux autels (`altars`) | `Perk`, `Bonus`, `Talent` |
| Affliction | `Affliction`, `Afflicted` | Ce qu'un don laisse sur l'ennemi touché : `MARKED` (marqué), `SHOCKED` (l'éclair y a sauté), `SLOWED` (ralenti) ou `FROZEN` (gelé) | `Debuff`, `Effect` |
| Éclair | `leapLightning`, `SHOCKED` | Part d'un coup donné avec `JUSTICE`, qui saute de l'ennemi frappé à ses voisins | `Arc` (l'ouverture d'un coup) |
| Arme trouvée | `WeaponDef`, `Hero.weapon` | Remplace le coup de base par une autre capacité du héros | `Item`, `Loot` |
| Garnison | `garrison` | Défenseurs qui arrivent quand la lumière est posée, ou avec la ruine qui les loge | `Reinforcements` (tout ce qui arrive) |
| Guetteur | `lurkers` | Assaillant présent dès le départ : il ne compte pas dans une vague | `Ambusher`, `Sentinel` (un type d'unité) |
| Liste de comportements | `BehaviorDef`, `behaviors`, `BehaviorChoice` | Comportements d'un type d'unité, par priorité ; le premier valide gagne | `Behavior tree` |
| Condition | `EnemyCondition`, `when` | Ce qui rend un comportement valide, et l'ennemi qu'il concerne : `ENEMY_PERCEIVED`, `ATTACKED`, `BANNER` | `Trigger` (réservé à `UnitTrigger`) |
| Perception | `PerceptionDef`, `limitedPerception` | Distance à laquelle une unité remarque un ennemi (`radius`), et celle où elle l'abandonne (`leash`) ; sans limite (`null`) une fois alertée | `Aggro`, `Vision` |
| Agresseur | `attackerId` | Premier ennemi à avoir frappé l'unité, gardé tant qu'il vit et reste dans `leash` | `Killer` (réservé à la mort) |
| Tempérament | — | Façon de nommer une liste : hostile, pacifique, neutre. Absent du code, sauf des tests | `Personality` |
| Cible | `targetId` | Ennemi choisi par une décision, à attaquer (`ENGAGE`) ou à éviter (`AVOID`) | `Enemy`, `Focus` |
| Décision | `DecisionSystem`, `AbilityChoice`, `DecisionTrace` | Choix du comportement, puis de la cible, puis de la capacité, tous les 5 ticks ou plus tôt (engine.md §5.1) | `Think` |
| Capacité | `AbilityDef` | Kind paramétré en YAML (`pike_thrust`) | `Skill` (réservé à la compétence d'un héros, sa seconde capacité), `Spell`, `Attack` |
| Kind | `kind` | Effet codé d'une capacité : `melee_strike`, `ranged_shot`, `cleave_knockback`, `charge`, `terror_wave`, `blaze` | `Type` |
| Engagement | `MOVING → WINDUP` | Début d'une attaque, quand la cible est à portée | — |
| Windup | `windupTicks` | Délai entre le début d'une attaque et son impact | `Cast`, `Charge` (c'est un kind) |
| Recover | `recoverTicks` | Délai après l'impact avant de pouvoir agir | `Cooldown` (c'est autre chose) |
| Recharge | `cooldownTicks`, `cooldowns` | Délai avant de réutiliser une capacité, compté depuis l'engagement | — |
| Impact | — | Moment où une capacité produit son effet (`stateTicks == windupTicks`) | `Hit` (réservé au clip) |
| Dégâts | `Damaged`, `DamageType` | `HACK` (tranchant), `PIERCE` (perforant), `CRUSH` (contondant) | `Slash`, `Blunt` |
| Armure | `armor` | Fraction de dégâts absorbée, par type | `Defense` |
| Bonus | `bonus` | Multiplicateur de dégâts contre un tag | `Multiplier` |
| Projection | `KnockedBack`, `KnockbackBlow`, `KnockbackMotion` | Déplacement imposé par un coup ; un gel (`isFreeze`) en est un, que rien n'interrompt | `Push`, `Stun` |
| Charge | `ChargeMotion`, `ChargeKind` | Course en ligne droite qui frappe et projette ce qu'elle touche, une fois par ennemi | `Dash`, `Rush` |
| Onde de terreur | `TerrorWaveKind` | Capacité sans dégâts qui effraie les ennemis à portée | `Scream`, `Fear aura` |
| Peur | `Fear`, `Frightened` | Effet temporaire : l'unité fuit sa source (comportement `FLEE`), sans décider ni attaquer. Un héros et une bannière l'ignorent (`isFearless`) | `Panic`, `Debuff` |
| Projectile | `Projectile` | Tir guidé d'un `ranged_shot` | `Arrow`, `Bullet` |
| Portée | `range`, `preferredRange` | Distance bord à bord | `Reach` |
| Distance bord à bord | `edge` | Distance entre centres moins les deux rayons | — |
| Intent | `MovementIntent` | Ce que le combat demande au mouvement : `HOLD`, `SEPARATE_ONLY`, `APPROACH`, `FLEE` | `Order`, `Goal` |
| Séparation | `separation` | Force qui écarte les alliés trop proches | `Avoidance` |
| Grille de navigation | `NavGrid`, `NavCell`, `Navigation` | Cases praticables et leur coût pour les unités de mêmes `crossings`, construites depuis l'arène | `Map`, `Mesh` |
| Terrain | `Terrain`, `TerrainZone` | Ce dont une case est faite : sol, mur, eau, échelle, tour (trop haute pour être survolée) | `Block`, `Biome` |
| Traversée | `traversal` | Terrains qu'un type d'unité sait franchir, et le temps qu'y prend un bloc | `Skill`, `MovementType` |
| Vol, altitude | `flies`, `altitude`, `crossings` | Une unité volante survole tout sauf les tours ; `crossings` réunit ce qu'une unité franchit, au sol ou en vol | `Hover` |
| Appui | `Footing` | Ce qui porte une unité : sol, dessus d'un mur, ou échelle entre les deux | `Layer`, `Floor` |
| Élévation | `elevation` | Blocs montés par une unité depuis le pied des murs ; l'`altitude`, elle, est fixe et propre au vol | — |
| Hauteur d'une unité | `UnitState.height` | Élévation + altitude : ce que compare la portée en hauteur | — |
| Nage | `swim`, `isInWater`, `isDeep`, `SWIM_DEPTH` | Traversée de l'eau, où l'unité s'enfonce ; `isDeep` le dit d'une case, `isInWater` d'une unité | — |
| Se pousser | `pushes` | Deux unités à la même hauteur qui s'écartent l'une de l'autre, sauf deux alliés à une échelle tant que l'un est en route, ou à son abord si l'un cède le passage, et un héros parmi ses alliés | — |
| Montée | `Climbing`, `climb` | Monter ou descendre une échelle, à la verticale, sans quitter sa case | — |
| Atteindre | `reaches`, `canReach` | Avoir une cible à portée et à une hauteur où la capacité porte ; `canReach` : un chemin mène là | — |
| À la même hauteur | `isLevelWith` | Deux unités au sol dont les élévations diffèrent de moins d'un corps, ou deux unités volantes | — |
| Portée en hauteur | `heightRange`, `HeightRange` | De combien de blocs une capacité monte et descend, en plus de sa portée à plat | — |
| À bout de bras | `ARMS_LENGTH` | Portée en hauteur par défaut d'un coup porté par le corps : épée, coup circulaire, charge | — |
| But d'un chemin | `Goal` | Où un chemin doit mener : un point, une distance d'arrivée et des hauteurs ; ni un comportement, ni un intent | `Target` |
| Région | `regions`, `RegionCells` | Cases qu'un chemin relie, pour un type d'unité | `Zone`, `Area` |
| Distance d'arrivée | `arrivalDistance` | Distance, entre centres, à laquelle une unité est arrivée à son but | `Reach` |
| Chemin, route | `UnitPaths`, `Route` | Cases qu'une unité suit pour contourner ou franchir un terrain | `Waypoints` |
| Clearance | `clearance` | Distance d'une case au carré le plus proche fermé à qui s'y tient | — |
| Arène | `ArenaDef` | Terrain de bataille et zones de déploiement | `Map`, `World` (réservé à l'état interne) |
| Lieu | `PlaceDef`, `Place`, `places` | Point nommé de l'arène, ou base d'une équipe, où un `Advance` ou un `Lead` mène | `Waypoint`, `Location` |
| Zone de déploiement | `deployZones` | Rectangle de cases où une équipe place ses unités | `Spawn` |
| Scénario | `ScenarioDef` | Arène, graine, armées et durée maximale | `Level`, `Preset` |
| Formation | `Formation`, `rows`, `spacing` | Disposition en rangs d'une entrée d'armée ; chaque unité y reçoit une `Position` (`x`, `z`) | — |
| Commande | `Command` | Seule entrée extérieure du moteur : `StartBattle`, et celles d'un siège (`SiegeCommand`) | `Action`, `Input` |
| Tick | `tick` | Pas de simulation (1/20 s) ; seule unité de temps | `Frame` |
| Graine effective | `seed` | Graine du scénario, ou valeur de `--seed` si elle est fournie | — |
| Hash d'état | `stateHash`, `h`, `StateHash` | Empreinte de l'état complet à un tick | `Checksum` |
| Monde | `World`, `WorldFactory` | État interne complet de la simulation, lu et écrit par les systèmes | `State`, `Context` |
| Système | `…System`, `TickSystem` | Étape d'un tick qui fait évoluer le monde (un par phase 2 à 8, et `SiegeSystem` à la fin de la phase 1) | `Handler`, `Processor` |
| Collecteur de debug | `DebugCollector`, `RecordingDebugCollector` | Reçoit les traces de décision et de steering d'un tick, en mode debug | `Logger` |
| Requête spatiale | `SpatialQuery`, `unitsNear` | Recherche des unités vivantes proches d'un point ; `unitsNear`, de celles qui sont peut-être à portée d'une unité, à filtrer avec `edge` | `Index`, `Lookup` |
| Grille spatiale | `UniformGrid`, `GridSpatialQuery` | Unités rangées par cases carrées, reconstruite à chaque tick : accélère la requête spatiale sans en changer les résultats | `Quadtree` |
| Photo | `Photo` | Positions copiées au début de la phase 6, puis avant chaque itération de collision ; les calculs la lisent pendant que les unités bougent | `Snapshot` |
| Collisions | `Collisions` | Écartement des unités vivantes qui se chevauchent, après l'intégration | `Physics` |
| Arène ASCII | `asciiArena`, `AsciiArena` | Arène dessinée en texte (`.` sol, `#` mur, `~` eau, `H` échelle, `T` tour), pour les tests | — |
| Réglage | `Tuning` | Constantes nommées d'engine.md | `Config`, `Settings` |
| Générateur aléatoire | `Rng` | xoshiro256** à graine, seule source d'aléa du moteur | `Random` |
| Maths du moteur | `EngineMath` | Seule porte vers les fonctions mathématiques (StrictMath) | `MathUtils` |
| Événement de domaine | `BattleEvent` | Fait passé, émis pendant un tick | `Message` |
| Règle | `…Rule`, `MatchDefinitionRule`, `MatchDefinitionRules` | Invariant nommé comme une phrase (`UnitsDeployInsideTheirZoneRule`) ; `MatchDefinitionRules` les applique dans l'ordre d'engine.md §4 | `Validator` |
| Session | `MatchSession` | Une partie en cours avec sa trace et son replay | `Runner` (réservé au serveur) |
| Replay | `Replay` | Entrées d'une partie, qui suffisent à la reproduire | `Recording` |
| Trace | `TraceSink`, fichier JSONL | Sorties d'une partie tick par tick | `Log` |
| Statistiques d'équipe | `TeamStats`, `TeamStatsTally` | Survivants, dégâts infligés et victimes d'une équipe, écrits dans la ligne `end` de la trace ; `TeamStatsTally` les cumule depuis les événements | `Score` |
| Lecture d'un replay | `ReplayPlayback` | Soumet chaque commande d'un replay juste avant le tick où elle s'applique | `Player` |
| Accumulateur de verdict | `VerdictAccumulator` | Construit tick par tick le verdict de `VerifyReplay` après les empreintes ; le serveur s'en sert pendant `/replay play` | `Checker` |
| Format de replay | `ReplayFormat` | Ce qui rend un replay jouable : version du format, commandes triées par tick, premier `StartBattle` atteignable | `Schema` |
| Golden | `data/goldens/` | Replay de référence vérifié en CI | `Snapshot` |
| Scénario résolu | `ResolvedScenario` | Définition de partie prête à jouer, avec ses empreintes | — |
| Verdict | `Verdict`, `Diverged`, `FingerprintMismatch` | Résultat de la vérification d'un replay | `Result`, `Status` |
| Empreinte | `Fingerprints` | SHA-256 de l'arène, du scénario et du contenu | `Checksum` |
| Contenu | `ContentCatalog` | Unités, arènes, scénarios de `data/` | `Config` |
| Erreur de contenu | `ContentException` | Problème de chargement de `data/`, qui nomme le fichier et la clé en cause | `ParseError` |
| Validation des modèles | `ModelValidator` | Vérifie qu'un `.bbmodel` contient les clips d'une unité, et que ceux des capacités et de la mort durent ce que dit le YAML | — |
| Renderer | `UnitRenderer` | Affichage des unités dans Minestom | `View` |
| Code de kind | `AbilityKind`, `AbilityKinds` | Classe qui code un kind (`MeleeStrikeKind`, `RangedShotKind`, `CleaveKnockbackKind`, `ChargeKind`, `TerrorWaveKind`, `BlazeKind`) ; `AbilityKinds` la retrouve par son nom | `Strategy`, `Handler` |
| Calcul des dégâts | `Damage` | Formule d'engine.md §7 et son application à une cible | `DamageCalculator` |
| Direction de frappe | `strikeX`, `strikeZ` | Direction d'un coup en arc : vers la cible principale vivante, sinon selon le `yaw` | — |
| Cible vivante | `livingTargetOf` | Cible encore présente dans le monde, et vivante, sinon aucune | — |
| Ordre des tags | `tagOrder` | Ordre de déclaration de `UnitTag`, dans lequel on multiplie les bonus et on somme les préférences | — |
| Clip | `clip`, `animation`, `AnimationSet` | Animation nommée d'un modèle Blockbench (`idle`, `walk`, `slash`, `hit`, `death`…), jouée en boucle ou une fois | `Anim`, `Sequence` |
| Modèle | `UnitModel`, `BlockbenchModel`, `blockbenchModel` | Ce qui montre une unité, dessiné un tick sur deux sans spectateur à moins de 32 blocs. Modèle complet : `BlockbenchModel`, un os par entité d'affichage | `Mesh`, `Skin` |
| Modèle de loin | `<model>_far.bbmodel`, `farModelId`, `PageModel` | Version allégée du modèle, montrée en une seule entité pour une unité qui n'est pas parmi les plus proches d'un joueur ([ADR 0026](decisions/0026-modeles-de-loin.md)) | `LOD`, `Impostor` |
| Apparence | `ModelLook`, `UnitLooks`, `full`, `far` | Une façon de montrer un type d'unité : ses clips et le modèle qui les joue ; complète ou de loin | `Skin`, `Variant` |
| Budget de détail | `DetailBudget`, `detailedUnits` | Les unités montrées avec leur modèle complet, en nombre borné : les plus proches d'un joueur | `LodManager` |
| Pose | `Pose`, `BonesPose`, `BonePose` | Ce qu'un modèle montre à un tick d'un clip | `Frame`, `Keyframe` |
| Rotation | `Turn` | Rotation d'un cube ou d'un os, quand une page est fabriquée | `Matrix` |
| Page | `Page`, `PageBaker` | Pose d'un modèle de loin, fabriquée d'avance comme un modèle d'item | `Sprite` |
| Folioscope | `FlipBook` | Les pages d'un clip, une tous les 2 ticks | `SpriteSheet` |
| Unité affichée | `ShownUnit`, `shownUnits` | Unité qu'un renderer montre, avec ce qu'il en retient (son clip en cours, sa dernière position) | `RenderedEntity` |
| Os | `BONES`, `bones` | Partie articulée d'un modèle Blockbench, affichée par une entité d'affichage | `Part`, `Joint` |
| Pack de modèles | `WseeModelPack` | Conversion des `.bbmodel` en pack de ressources, pages des modèles de loin comprises, et en données d'os que WSEE lit à l'exécution | `ResourceManager` |
| Spectateur | `addViewer`, `removeViewer` | Joueur à qui un renderer envoie les modèles des unités | `Watcher`, `Observer` |
| Pilote de rendu | `RenderDriver` | Seul appelant d'un renderer : traduit chaque `TickOutput` en apparitions, événements, mises à jour et disparitions, des unités puis des projectiles ([contracts.md C4](contracts.md#c4--rendu-fortlisaappsserverrender)) | — |
| Renderer provisoire | `PlaceholderRenderer` | Renderer sans modèle : un bloc de laine par unité | `DebugRenderer` |
| Jauge de points de vie | `HealthGaugeRenderer` | Fine barre au-dessus d'une unité blessée, à la couleur de son équipe | `HealthBar`, `Nameplate` |
| Retard du client | `CLIENT_DELAY_TICKS` | Ticks qu'un client met à montrer un modèle là où le moteur le place ; blessures et jauges attendent autant | `Lag`, `Latency` |
| Blessure affichée | `WoundRenderer` | Éclats rouges à la poitrine d'une unité qui subit des dégâts | `Blood`, `HitEffect` |
| Renderers superposés | `LayeredUnitRenderer` | Le renderer d'unités du serveur, piloté par `RenderDriver` à travers `PlayedHeroRenderer` : transmet chaque appel à ses couches, le corps (`FallbackRenderer`), les blessures et les jauges | — |
| Renderer de projectiles | `ProjectileRenderer` | Affichage en écriture seule des projectiles d'un `TickOutput`, piloté par `RenderDriver` ([contracts.md C4](contracts.md#c4--rendu-fortlisaappsserverrender)) ; `WseeRenderer.projectiles` montre le modèle `arrow` | — |
| Renderer de projectiles provisoire | `PlaceholderProjectileRenderer` | Renderer de projectiles sans modèle : un `item_display` de flèche par projectile | — |
| Cap d'un projectile | `ProjectileHeading` | Lacet et tangage Minecraft d'un projectile, vers la poitrine de sa cible : la direction de son vol | `Direction`, `Orientation` |
| Projectile affiché | `shownProjectiles` | Projectile dont le renderer montre le modèle | — |
| Projectile qui atterrit | `landingProjectiles` | Projectile retiré par le moteur, encore montré le temps que le client le voie toucher | — |
| Génération de l'arène | `ArenaGenerator` | Pose dans l'instance les blocs décrits par l'`ArenaDef` ([ADR 0009](decisions/0009-arene-generee-source-unique.md)) | `WorldEdit`, `Schematic` |
| Boucle du serveur | `MatchRunner` | Tâche planifiée à chaque tick : remplace la session demandée, lui transmet les commandes, la fait avancer et pilote le rendu ([architecture.md §Serveur](architecture.md#serveur-minestom-appsserver)) | `GameLoop` |
| Plan de session | `SessionPlan` | Ce dont une nouvelle session est faite (scénario résolu, graine, replay éventuel) ; `/battle reset` en refait une session | — |
| Fichier de trace | `TraceFiles`, `TraceFile` | Ouverture du fichier de `/trace record on` et le `TraceSink` qui l'écrit | — |
| Surcouche de debug de navigation | `NavDebugOverlay` | Particules de `/debug nav` : centres et cercles de collision du moteur, cases non praticables pour une unité qui ne fait que marcher | `NavDebugView` |
| Scène de l'arène | `ArenaStage` | Ce que l'instance montre autour des unités : l'arène de la session, les particules de debug, les lignes du chat | `InstanceDisplay`, `WorldManager` |
| Écouteur de la boucle | `MatchRunnerListener` | Ce que `MatchRunner` prévient depuis la tâche du tick : nouvelle session, tick joué, ligne de chat | `Observer` |
| Joueurs du serveur | `ServerPlayers` | Arrivées, départs et gestes des joueurs, lus par la tâche du tick avant `MatchRunner` | `PlayerManager` |
| Joueur d'un siège | `HeroPlayer`, `SiegeRoster` | Un joueur Minecraft et ce que le serveur sait de son héros ; `SiegeRoster` les tient tous, avec le siège en cours (`LiveSiege`) | — |
| Gestes d'un siège | `SiegeControls`, `Gesture` | Clics et touches des joueurs, traduits en commandes par la tâche du tick | `InputHandler` |
| Scène d'un siège | `SiegeStage`, `SiegeHud`, `SiegeWords`, `DwellingWords`, `HeroBlows`, `ShockRing`, `SkillCooldown` | Ce que ses joueurs voient et entendent : textes et barre de la bannière, coups donnés et reçus, cercle de l'onde de choc, recharge de la compétence | `SiegeView` (sortie du moteur) |
| Corps et équipement du joueur | `HeroBody`, `HeroOutfit` | Garde le joueur sur son héros ; ce qu'il tient en main | — |
| Arme tenue | `HeldWeapon`, `WeaponShape`, `BladeLook`, `HeldWeaponPack` | L'arme d'un joueur telle qu'il la voit dans sa main : une forme (`SWORD`, `LANCE`) et l'aspect que lui donne un don (`BladeLook`) | `Skin`, `Weapon` (celle du moteur, à trouver) |
| Clip d'arme | `HeldClip` | Geste de la main, joué en changeant l'item à chaque tick ; le coup se voit au tick `strikeTick` | `Swing` |
| Héros joué | `PlayedHeroRenderer` | Renderer qui cache le modèle d'un héros : le corps de son joueur le montre | — |
| Scène d'une demeure | `DwellingStage`, `DwellingSights`, `Sight`, `DwellingLights`, `OfferedGifts`, `Afflictions`, `Fires`, `NextDoor` | Ce qu'une demeure montre, jouée ou rejouée : la nuit et ce que la lumière éclaire, les objets à portée de main, les dons offerts, la porte suivante | — |
| Mains du héros | `HeroHands`, `HeroBlow` | Ce que le héros tient, tick après tick : son arme, à l'aspect du dernier don reçu, et le geste de chaque coup | — |
| Écouteurs groupés | `MatchRunnerListeners` | Plusieurs `MatchRunnerListener` en un, appelés dans l'ordre | — |
| Parapet | `Parapets` | Barrières invisibles au bord des murs d'un siège : un joueur n'en tombe pas | — |
| Serveur du jeu | `FortLisaServer` | Le serveur du jalon 1 sur un processus Minestom : instance, commandes de joueur, tâche du tick | `GameServer` |
| Trace tolérante | `FailSafeTraceSink` | `TraceSink` du serveur qui abandonne une trace devenue impossible à écrire, sans gêner la bataille | — |
| Fichiers de trace JSONL | `JsonlTraceFiles` | `TraceFiles` du serveur : `run/traces/<scénario>-<horodatage>.jsonl.gz`, écrit par `JsonlTraceSink` | — |
| Renderer de repli | `FallbackRenderer` | Le corps des unités : chacune, avec les événements qui la concernent, va au renderer WSEE si son `.bbmodel` est converti, sinon à `PlaceholderRenderer` ([ADR 0015](decisions/0015-verdict-spike-wsee.md)) | — |
| Lignes du chat | `ChatLines` | Toutes les lignes que le serveur écrit dans le chat, des commandes comme de la tâche du tick, aux formats du CLI quand il en a un (`ERROR`, `RESULT`, `DIVERGED`, `FINGERPRINT_MISMATCH`) | `Messages` |
| Commande de joueur | `…Command` de `fortlisa.apps.server.command` | Commande Minestom tapée dans le chat (`/scenario`, `/battle`, `/replay`, `/trace`, `/debug`), distincte de la `Command` du moteur ; elle ne touche jamais la session : elle dépose une demande que la tâche du tick applique | — |
| Demande de spectateur | `ViewerRequest` | Arrivée ou départ d'un joueur, déposé par les écouteurs de Minestom ; la tâche du tick l'applique à `WseeRenderer` (`addViewer`, `removeViewer`) et à `SiegeControls` (`welcome`, `dismiss`) | — |
| Demande de trace | `TraceRequest` | `START` ou `STOP`, déposé par `/trace record on\|off` ; la tâche du tick ouvre ou ferme le fichier de trace de la session | — |
| Racine de composition | `main` de `:apps:cli` et de `:apps:server` | Le seul endroit qui demande des objets à Koin (`koinApplication { … }.koin.get()`) dans le code de production ; les tests construisent le même graphe. Partout ailleurs, injection par constructeur ([ADR 0022](decisions/0022-injection-de-dependances-koin.md)) | `ServiceLocator` |
| Module Koin | `cliModule`, `serverModule`, `localServerModule` | Définitions Koin d'une app : quels adaptateurs, commandes et objets du jeu construire, et avec quoi. `serverModule` décrit le jeu sur un processus Minestom ; `localServerModule` lui donne les adaptateurs de `make server`, les tests, leurs propres valeurs (faux ou adaptateurs réels) | `Container`, `Injector` |
| Rig | `rig`, `rigOf` | Squelette d'un modèle dans le générateur (`assets/models/generator`) : ses os, la prise des mains et l'appui des pieds ; sans rapport avec le moteur | `Skeleton` |
| Garde | `stance` | Pose dont partent et où reviennent les clips d'une unité, sauf `death` qui n'y revient pas ; `walk` peut en prendre une variante (`walkStance`) | `Idle` (c'est un clip) |
| Prise | `grip`, `held` | `grip` : point du poing où une arme est tenue ; `held` : os d'une arme, orienté par la pose et non par la main | `Socket` |

## Méthode

| Terme | Définition |
|---|---|
| Stream | Lot de travail parallélisable d'un jalon (J1 : A à H), avec sa branche et son périmètre d'écriture |
| Contrat | Type ou format partagé entre modules ([contracts.md](contracts.md)), qui ne change que par une PR `contract:` |
| Spike | Expérimentation limitée dans le temps, conclue par un ADR |
