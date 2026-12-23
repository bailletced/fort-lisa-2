# 0007 — E2E avec les faux joueurs de Minestom, pas Mineflayer

**Statut :** Acceptée (2026-12-22)

## Contexte
Minestom ne parle que la dernière version du protocole. Mineflayer prend souvent du retard (par exemple, des identifiants de paquets faux sur 26.1.2). MockBukkit et run-paper ne s'appliquent pas à Minestom.

## Décision
Les tests d'intégration et E2E utilisent le module `net.minestom:testing` (JUnit 5, `@EnvTest`, `Env`, instances et faux joueurs en mémoire). Mineflayer sera reconsidéré à partir de J5.

## Conséquences
- Rapide, sans réseau, sans dépendre d'un client tiers.
- Le pipeline client réel (rendu, pack de ressources) n'est pas couvert : il reste vérifié par des sessions manuelles (niveau « Ressenti » de test-strategy.md).
- Vérifier les noms exacts de l'API sur la version épinglée : la documentation trouvée provenait d'un miroir non officiel.
