# 0015 — Verdict du spike WSEE : WSEE 13.0.4 derrière `WseeRenderer`

**Statut :** Acceptée (2026-12-24 ; proposée le 2026-12-23 par le stream G).

**En bref :** verdict positif sous conditions. 200 modèles à 8 os coûtent 1,3 à 1,7 ms par tick en moyenne et 3,0 à 4,2 ms au p99 (encodage à part, ~0,9 à 1,4 ms) contre un budget de 50 ms au p99 ; sur `stress-100v100` avec les 4 modèles du stream H, le serveur entier tient 1,2 ms en moyenne et 4,7 ms au p99. Une rupture avec Minestom 26.4.1 a été contournée, puis évitée (voir *Mise à jour*) ; restent un seul canal de clip unique, pas de positionnement dans un clip, un état global et un dépôt Maven auto-hébergé.

## Contexte
L'[ADR 0006](0006-rendu-unitrenderer-wsee.md) met le rendu derrière `UnitRenderer` et demande un spike sur WorldSeedEntityEngine (WSEE) : compatibilité avec la version épinglée (Minestom `2026.12.17a-26.4.1`, Minecraft 26.4.1, [ADR 0014](0014-versions-retenues.md)), coût par tick pour 200 modèles à 8 os, qualité de l'API. Le spike vit dans `apps/server/src/**/render/wsee/**` : `WseeRenderer`, `WseeModelPack`, et un pilote de test (`SpikeRenderDriver`, l'ordre de C4) en attendant le `RenderDriver` du stream F.

**WSEE aujourd'hui :** dépôt `AtlasEngineCa/WorldSeedEntityEngine` (Apache-2.0, ~225 étoiles, dernier commit `3fc0a64` du 2026-08-28, qui est la 13.0.4). Publié **hors de Maven Central**, sur un Reposilite tenu par l'auteur : `https://reposilite.atlasengine.ca/public`, coordonnées `net.worldseed.multipart:WorldSeedEntityEngine`. La 13.0.4 est compilée en Java 25 contre Minestom `2026.07.22-26.2`, déclaré `compileOnly` : c'est notre Minestom qui tourne. Dépendances d'exécution : commons-io, zt-zip, javax.json (glassfish) ; Gson vient de Minestom.

**Fonctionnement :** `PackBuilder.generate` lit les `.bbmodel` d'un dossier (le JSON de Blockbench, format générique accepté, structure `groups` du format 5 comprise) et écrit le pack de ressources (un modèle d'item par os, choisi par `custom_model_data` sur `magma_cream` via un `range_dispatch` dans `assets/minecraft/items/`) et les fichiers `model.geo.json` et `model.animation.json` lus à l'exécution. `ModelEngine.loadMappings` charge ces données. Un modèle est une sous-classe de `GenericModelImpl` : une entité `item_display` par os, passagère d'un armor stand racine. `AnimationHandlerImpl` planifie une tâche par modèle (début de tick) qui interpole les clips et n'envoie que les transformations qui changent. Le `yaw` ne passe pas par la racine, qui reste à 0 : chaque os est tourné (`setView`, deux paquets de rotation par os).

### Mesures
`WseeRendererPerfTest` (`:apps:server:integrationTest`, `net.minestom:testing`). **Charge synthétique**, pas `stress-100v100` : le `RenderDriver` et la session du serveur (streams D et F) ne sont pas fusionnés, et la charge doit rester reproductible sans moteur. Elle est plus dure qu'une vraie bataille sur un point, le `yaw` des marcheurs qui change à chaque tick (16 paquets par modèle et par tick), et plus légère sur un autre : au plus 150 unités bougent à la fois, et 50 restent sur place.
- 200 modèles de 8 os (`spike_soldier.bbmodel`, ressource de test), vus par un joueur de test ;
- ids 1 à 150 : cycle de 40 ticks décalé par id, 15 ticks de `slash` sur place (8 en WINDUP, 7 en RECOVER), puis 25 ticks de `walk` à 0,2 bloc par tick, en aller-retour sur 8 blocs ; leur `yaw` change à **chaque** tick ;
- ids 151 à 200 : sur place, un `slash` tous les 20 ticks (8 en WINDUP, 12 en RECOVER), `yaw` fixe ;
- un `Damaged` (clip `hit`) sur une unité sur dix par tick, infligé par sa voisine.

Un tick mesuré = les appels C4 + `env.tick()` (tâches d'animation de WSEE, tick des entités, remise des paquets à la connexion). 200 ticks de chauffe, puis 5 séries de 1 000 ticks ; on garde la médiane des 5 séries, comme l'[ADR 0013](0013-cible-100v100.md). Percentiles au rang le plus proche. Le joueur de test répond aux keep-alive, comme un client : la charge ne change pas en cours de mesure. Conteneur `dev` (8 cœurs, JDK 25, tas de test de 512 Mo par défaut), machine partagée avec les builds d'autres streams.

| Mesure (trois exécutions, machine calme, médiane de 5 séries chacune ; plage sur les trois) | Valeur |
|---|---|
| Durée du tick (pilote + renderer + tick Minestom), moyenne / médiane | 1,3 à 1,7 ms / 1,2 à 1,4 ms |
| p95 / p99 / max (médiane des 5 séries) | 1,9 à 2,7 ms / 3,0 à 4,2 ms / 3,8 à 15 ms |
| dont pilote + renderer (moyenne) | 0,24 à 0,35 ms |
| Pauses GC sur 1 000 ticks (collecteurs stop-the-world seulement) | 25 à 42 ms |
| Entités | 1 801 : 200 × (8 os + 1 racine), plus le joueur |
| Paquets par tick et par joueur | ~3 516 : ~1 200 `EntityRotation` et ~1 200 `EntityHeadLook` (le `yaw` des 150 marcheurs), ~1 020 métadonnées de transformation, ~90 positions |
| Octets par tick et par joueur, non compressés | ~57 Ko, soit ~1,1 Mo/s |
| Encodage de ces paquets, mesuré à part (médiane de 5 passes, encodeur chaud) | ~0,9 à 1,4 ms par tick |

Le tick complet reste donc au plus à **~1,7 + 1,4 ≈ 3,1 ms** en moyenne pour un joueur, encodage compris. Minestom encode un paquet de spectateurs une seule fois (`CachedPacket`) puis le copie à chaque connexion : on s'attend à ce que l'encodage ne croisse pas avec le nombre de joueurs, contrairement aux octets et à leur copie ; c'est à vérifier quand F refera la mesure. Le budget de l'ADR 0013 (p99 < 50 ms) garde une large marge. Les versions précédentes de ce spike, mesurées avec une machine chargée (d'autres builds à 100–300 % CPU) et sans réponse aux keep-alive, allaient jusqu'à une moyenne de 7,0 ms et un p99 de 32 ms : `ServerPerfTest` (stream F) sera aussi sensible à cette contention.

**En CI :** `integration.yml` exécute `:apps:server:integrationTest`, donc cette mesure, sur chaque PR. Le test ne bloque que sur le travail fait (1 801 entités, au moins 200 métadonnées par tick) et sur une moyenne < 10 ms (< 20 ms avec `CI=true`, machines plus lentes et partagées) : il attrape une régression d'un ordre de grandeur, pas un dépassement du budget. Il ne remplace pas la porte de l'ADR 0013, qui mesure le serveur entier (moteur, session, rendu) sur `stress-100v100`.

Limites : charge synthétique (voir plus haut) ; `TestConnection` garde les paquets en objets (encodage mesuré à part, pas de réseau) ; un seul joueur ; aucun client réel n'a affiché le pack. **À refaire** quand F aura fusionné : la même mesure avec son `RenderDriver` sur `stress-100v100`, puis basculer ces tests sur `RenderDriver` et supprimer `SpikeRenderDriver` (fait, voir ci-dessous).

**Refait par F sur `stress-100v100`** (`ServerPerfTest`, `MatchRunner` + `RenderDriver`, les 4 modèles du stream H, un spectateur ; une bataille entière de chauffe, puis la bataille mesurée, du tick de démarrage de la session à la fin, 1 312 ticks) : moyenne 1,21 ms, p99 4,7 ms, max 122 ms (le tick de démarrage, qui construit les 200 modèles) ; `PlaceholderRenderer` dans les mêmes conditions : 0,21 / 0,53 / 10 ms. Une seule exécution. Le p99 est plus haut que celui de la charge synthétique, sans doute à cause du combat (moteur compris) et des clips de spawn et de mort ; il reste loin du budget de l'ADR 0013. Ce test n'impose la porte de l'ADR 0013 qu'à `PlaceholderRenderer` ; la variante WSEE affiche ses chiffres et ne bloque que sur une moyenne < 10 ms (< 20 ms avec `CI=true`), comme `WseeRendererPerfTest`. La charge synthétique, refaite à travers `RenderDriver` (`WSEE_BENCH`) : moyenne 1,54 ms, p99 4,2 ms, encodage ~1,1 ms par tick. La vérification avec plusieurs spectateurs reste ouverte pour J2. Les tests de comportement de `render/wsee` passent désormais par `RenderDriver`, et `SpikeRenderDriver` est supprimé.

**Modèles réels :** les 4 modèles du stream H (`assets/models/*.bbmodel`) passent par `WseeModelPack`, apparaissent avec une entité par os qui porte des cubes plus la racine (9 pour `footman`, 8 pour les autres) et jouent leur clip d'attaque jusqu'au bout (test `the four models of stream H convert, spawn one entity per displayed bone and play their clips`). Leur groupe `root`, sans cube, ne gêne pas l'armor stand racine de WSEE, qui porte le même nom : le groupe ne crée pas d'entité. `WseeRendererPerfTest` mesure avec le modèle du spike ; `ServerPerfTest` avec les 4 modèles.

### Compatibilité avec la version épinglée
- **Une rupture à l'exécution, contournée localement.** Depuis Minestom 2026.12, `EquipmentHandler.getEquipmentsPacket()` renvoie `null` pour une entité sans équipement ; `BoneEntity.updateNewViewer` (WSEE) l'envoie sans test au nouveau spectateur, et la connexion lève une `NullPointerException` : aucun modèle ne peut être montré à un joueur. `BlockbenchModel.generateRoot()` fournit une racine (`EmptyEquipmentRootBone`) qui renvoie un emplacement vide, ce que Minestom `2026.07.22-26.2` envoyait. À signaler en amont. *(Depuis, la racine n'est plus un armor stand : voir* Mise à jour*.)*
- **Sources de WSEE recompilées contre Minestom 26.4.1** : seule `EmotePlayer` (paquet `gestures`) ne compile plus (`swingMainHand(boolean)` a disparu, 4 erreurs) : `NoSuchMethodError` si on l'appelle ; nous ne l'utilisons pas. `Pos.fromPoint`, utilisé par les os `hitbox` et `vfx`, est marqué pour suppression. Pour reproduire, dans le conteneur `dev` : `git clone https://github.com/AtlasEngineCa/WorldSeedEntityEngine wsee && git -C wsee checkout 3fc0a64 && javac -proc:none -d /tmp/wsee-out -cp "$CP" $(find wsee/src/main/java -name '*.java')`, où `$CP` liste les jars de `net.minestom:minestom:2026.12.17a-26.4.1` et de ses dépendances, de commons-io, zt-zip et javax.json, pris dans le cache Gradle.
- Les 20 tests de comportement de `WseeRendererTest` exercent le chemin que nous utilisons : chargement du pack (modèle du spike et 4 modèles du stream H), `init`, position et `yaw` (au spawn et en mouvement, sans paquet superflu), clips en boucle et uniques (redémarrage, `hit` pendant une attaque, fin de `death`), spectateurs ajoutés et retirés, `destroy` et `clear`, erreurs sur un id inconnu ou en double. Ils ne couvrent ni le contenu du pack de ressources ni son affichage.
- L'option JVM `--add-opens java.base/java.lang=ALL-UNNAMED` du README n'est plus nécessaire (aucune réflexion dans la 13.0.4 ; le README a aussi une version de retard).

### Qualité de l'API
- **Bien :** charge le `.bbmodel` tel quel (pas d'export Bedrock) ; `playRepeat` et `playOnce` avec fondu, `AnimationCompleteEvent` ; n'envoie que les os qui bougent ; Apache-2.0 ; code lisible et testé.
- **Moins bien :**
  - état statique global : `ModelEngine.loadMappings` garde un seul pack par JVM, et ajoute ses écouteurs au gestionnaire global à chaque appel ;
  - une tâche planifiée par modèle, cadencée par le scheduler de Minestom et non par nos `TickOutput` ; **pas de positionnement dans un clip** : WSEE joue un clip depuis son début au moment de l'appel et ne sait pas sauter à `tick − animationStartTick`. Une unité apparue en retard, ou un spectateur arrivé en cours de clip, est déphasée jusqu'au clip suivant ;
  - un seul canal pour les clips uniques : `hit` interrompt `slash` (pas de calque). À la fin d'un clip unique, WSEE reprend la boucle : `WseeRenderer` met donc `idle` en boucle au début d'une attaque (une unité ne marche pas en WINDUP ni en RECOVER), et arrête la boucle à `death`. À l'inverse, une boucle qui démarre pendant un clip unique (une unité qui repart en APPROACH avant la fin de son `slash`) n'est jouée qu'à la fin de ce clip : WSEE n'offre pas d'arrêt d'un clip unique, et nous l'acceptons pour le jalon 1 ;
  - à la fin de `death`, plus rien n'est envoyé : le client garde la dernière image dessinée, celle du tick précédant la fin, au lieu de revenir à la pose de repos (test `once death completes the unit keeps its last pose, without walking again`) ;
  - le `yaw` coûte deux paquets par os (16 par modèle) à chaque changement ;
  - les spectateurs se gèrent à la main (`addViewer`) ; pas de `pack.mcmeta` généré (`WseeModelPack` l'écrit) ; dépôt Maven auto-hébergé (disponibilité, une seule organisation) ;
  - noms d'os réservés, reconnus à leur nom :

| Nom d'os | Ce que WSEE en fait |
|---|---|
| contient `hitbox` | entités d'interaction invisibles, taillées sur les cubes : pas d'affichage |
| contient `vfx` | simple point de repère (particules, projectiles) : pas d'affichage |
| contient `seat` | point de montée d'une entité : pas d'affichage |
| `nametag` ou `tag_name` | ancre d'une étiquette de texte : pas d'affichage |
| `head` | affiché comme un os normal, plus un `yaw` de tête propre que seul `setHeadRotation` modifie |

  Le modèle du spike et les 4 modèles du stream H ont un os `head` : c'est sans effet, car `WseeRenderer` n'appelle jamais `setHeadRotation` (rotation de tête nulle) ; l'os s'affiche comme les autres (le test `a spawned unit shows one entity per bone of its model, plus the root` le compte).

## Décision
**Verdict positif, sous conditions :** `WseeRenderer` s'appuie sur WSEE 13.0.4.
- Version figée (`apps/server/wsee.gradle.kts`), dépôt limité au groupe `net.worldseed.multipart` (`settings.gradle.kts`, `exclusiveContent`), somme de contrôle dans `gradle/verification-metadata.xml`.
- Le serveur n'utilise de WSEE que `PackBuilder`, `ModelEngine.loadMappings`, `GenericModelImpl` et `GenericModel` (via `BlockbenchModel`), `BoneEntity`, `AnimationHandler` et `AnimationHandlerImpl`, confinés à `render/wsee/**` : une règle Konsist (`only the WSEE renderer package names WSEE`) l'impose, import ou nom complet. Jamais `EmotePlayer` ni les os `hitbox` ou `vfx`.
- Toute montée de Minestom relance `:apps:server:integrationTest`.
- `PlaceholderRenderer` reste le renderer de référence pour la parité et `ServerPerfTest` (ADR 0013).

## Conséquences
- Stream H : ses 4 modèles passent par `WseeModelPack` sans conversion (voir *Modèles réels*) ; éviter les noms d'os réservés ci-dessus (`head` excepté).
- Stream F :
  - le serveur appelle `WseeModelPack.load` une fois au démarrage ;
  - `WseeRenderer` exige `requireModels=true` : le `spawn` d'une unité dont le `.bbmodel` manque échoue avant toute entité, en nommant le modèle. Avec `requireModels=false`, F affiche cette unité avec `PlaceholderRenderer` ;
  - `WseeRenderer` n'est pas thread-safe : on ne l'appelle que depuis la tâche `MatchRunner` ; les écouteurs d'arrivée et de départ d'un joueur déposent une demande pour cette tâche ; un départ se termine par `removeViewer` ;
  - sous `MatchRunner`, WSEE prend un changement de clip avec un tick de retard : ses tâches d'animation tournent en début de tick, avant que la tâche du serveur n'appelle le renderer ;
  - la source `integrationTest` du spike s'efface devant la sienne, qui doit garder la propriété `minestom.inside-test` et l'exclusion de `integrationTest` de Kover (sans elle, Kover fait exécuter ces tests par `check`) : **fait**, dans `apps/server/build.gradle.kts` ; `wsee.gradle.kts` ne déclare plus que la dépendance à WSEE ;
  - refaire la mesure ci-dessus avec `RenderDriver` sur `stress-100v100`, puis faire passer les tests de comportement de `render/wsee` par `RenderDriver` et supprimer `SpikeRenderDriver` : **fait** (voir *Mesures*).
- Pack de ressources : `WseeModelPack` écrit le `pack.mcmeta` (format 104.0 de Minestom 26.4.1) ; l'affichage des modèles en client 26.4.1 réel est vérifié le 2026-12-24, avec le pack copié à la main : **fait**.
- J2 (pack de ressources) : servir le pack au client ; vérifier l'orientation (`mcYaw`) en client réel ; mesurer l'encodage et les octets avec plusieurs spectateurs ; mesurer le débit réel avec compression (~1,1 Mo/s par joueur non compressé dans la charge ci-dessus) ; envisager de n'envoyer un `yaw` que s'il change d'au moins un degré.
- Si WSEE ne suit plus Minestom, le **plan B** reste celui de l'ADR 0006, chiffré par ce spike : (1) convertir le `.bbmodel` (os, cubes, UV, textures) en un modèle d'item par os et un `range_dispatch` ; (2) une entité `item_display` par os, passagère d'une racine ; (3) échantillonner les clips (keyframes linéaires et Catmull-Rom) et n'envoyer que les transformations qui changent, avec l'interpolation du client (2 ticks) ; (4) clips pilotés par `animation` et `animationStartTick` de `UnitView`, donc positionnables, avec un calque pour `hit`. Environ 1 500 lignes, l'essentiel dans la conversion du pack.

## Mise à jour (2026-12-24, après le J1)
Les mesures et constats ci-dessus sont ceux du spike. Depuis, `WseeRenderer` a changé sur ces points :
- **WSEE ne joue plus les clips, il les calcule une fois.** Une pose ne dépend que du modèle, du clip et du tick : au premier spawn d'un modèle, `sampleClips` fait jouer chaque clip à WSEE sur un modèle que personne ne voit et garde la pose de chaque os à chaque tick (`ClipPoses`). Toutes les unités partagent ces poses ; `ClipPlayer` tient, par unité, la boucle, le clip unique et le fondu de 3 ticks. Recalculer chaque pose pour chaque unité prenait 69 % d'un tick à 1 000 unités. C'est le point (4) du plan B, sans le reste : la conversion du pack et les entités restent celles de WSEE.
- **`BlockbenchModel` écrit lui-même les paquets des os**, sans passer par les métadonnées des entités, mises à jour à l'arrivée d'un spectateur. L'échelle n'est envoyée que si elle change, et un `yaw` coûte un paquet par os au lieu de deux : le client ignore la rotation de tête d'un `display` (vérifié dans le client 26.4.1).
- **Une boucle fermée ne marque plus d'arrêt :** WSEE montrait deux fois de suite sa pose de départ, égale à celle de fin.
- **Un clip unique s'arrête :** une course (`move`, `charge.run`) le coupe au lieu d'attendre sa fin, et l'unité ne glisse plus sans bouger les jambes (`ClipPlayer.cutToLoop`).
- **`hit` n'interrompt pas tout :** ni une course, ni une fuite, ni les attaques d'une grande unité (`ShownUnit.steadyClips`).
- **Le `yaw` n'est envoyé que s'il se voit :** un client le reçoit en 256 pas par tour ; en deçà d'un pas, rien ne part.
- **Un modèle sans spectateur à moins de 32 blocs est dessiné un tick sur deux** (`ShownUnit.animate`), les os étant de toute façon interpolés sur 2 ticks par le client.
- **La racine d'un modèle est un `item_display` sans objet (`DisplayRootBone`), plus l'armor stand de WSEE :** à chaque tick, le client cherche autour de chaque armor stand, même `marker`, des entités à pousser, donc parcourt les milliers d'os des unités voisines. En 500 contre 500, 31 instantanés du fil de rendu sur 40 étaient dans la mise à jour des entités, dont 18 dans cette recherche ; le dessin n'en prenait que 7. L'afficheur glisse vers sa position en 3 ticks, comme l'armor stand. `EmptyEquipmentRootBone`, le contournement du paquet d'équipement `null`, disparaît avec lui.
- **Combien d'unités :** `make stress` ([tooling.md §Stress test](../tooling.md#stress-test)) remplace l'extrapolation depuis 200 modèles.

**Pour afficher plus d'unités encore :** le serveur n'est plus la limite, le client l'est : il met à jour, reçoit et dessine un `item_display` par os, soit 20 000 pour 1 000 unités. Pistes mesurées à 1 000 unités vues de loin (339 Ko par tick), non retenues à ce stade car elles se voient peut-être, ce que seul un essai en client dira :

| Piste | Données par tick |
|---|---|
| ne pas envoyer un os qui bouge de moins de 2 cm et 2° depuis le dernier envoi | 262 Ko (−23 %) |
| dessiner un tick sur quatre au-delà de 64 blocs, avec une interpolation de 4 ticks | 192 Ko (−43 %) |
| les deux | 161 Ko (−53 %) |

La piste qui allège aussi le dessin, une seule entité par unité éloignée, est retenue : [ADR 0026](0026-modeles-de-loin.md).

## Alternatives écartées
- **Renderer maison tout de suite :** WSEE fonctionne et tient le budget ; le plan B reste prêt.
- **bbstom (EmortalMC), hephaestus-engine :** non évalués : l'ADR 0006 ne demande que WSEE, avec un renderer maison pour plan B.
- **WSEE par JitPack ou en sources copiées dans le dépôt :** JitPack construit depuis Git sans garantie de reproductibilité ; copier les sources ferait de nous les mainteneurs.
