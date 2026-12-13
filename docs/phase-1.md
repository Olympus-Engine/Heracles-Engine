# Phase 1 — Fiabilité de l’API historique

## Migration depuis 1.2.0

- **Définitions et instances en double.** Un ID déjà inscrit ou une statistique
  déjà présente pour le même UUID provoque une `IllegalStateException`.
  L’inscription initiale et l’instance existante restent en place. Pour
  remplacer une instance, la supprimer puis la recréer explicitement.
- **Collections.** Les listes et maps retournées sont des snapshots immuables,
  y compris les listes de `getLoadedStatistics()`. Les listes conservent
  l’ordre de création. Utiliser les méthodes de `HeraclesData` pour modifier la
  structure. Les objets `IStatistic` sont toujours les instances d’origine.
- **Absences et validation.** Un UUID absent renvoie une liste vide, et une
  statistique absente renvoie `null`. Un ID vide ou composé d’espaces est
  refusé. Les méthodes de stockage refusent les entrées nulles, y compris un
  UUID nul renvoyé par `Statable.uuid()`.
- **Auto-enregistrement.** Le scan refuse les classes annotées invalides, les
  collisions et les constructeurs sans argument absents ou inaccessibles
  avant d’inscrire le lot. Un constructeur qui échoue à l’exécution remonte
  sa cause lors de la création de l’instance.
- **Concurrence.** La création et la suppression sont atomiques par UUID.
  Deux créations concurrentes peuvent appeler le fournisseur avant qu’une
  seule instance soit stockée. Les champs personnalisés des statistiques
  nécessitent leur propre synchronisation. Un snapshot global peut refléter
  différents instants pour différents UUID.

## Mesures

Les mesures rejouent les 23 scénarios de la [Phase 0](phase-0.md) avec le même
protocole. La recherche d’une valeur et la recherche d’une liste correspondent
à deux opérations distinctes. La première consulte l’index. La seconde
consulte l’index puis copie les références de la liste.

Campagne du 11 décembre 2026 sur la même machine que la Phase 0, sous
Amazon Corretto 21.0.8, avec un heap de 1 Gio, G1GC et le profileur JMH
`gc`. Les valeurs ci-dessous concernent le profil homogène de 1 000 entités
et 20 statistiques. Les lectures suivent l’ordre aléatoire.

| Opération | Phase 0 (ns/op) | Phase 1 (ns/op) | Phase 0 (o/op) | Phase 1 (o/op) |
|---|---:|---:|---:|---:|
| Lecture par référence directe | 3,52 ± 0,49 | 7,26 ± 4,24 | < 0,01 | < 0,01 |
| Recherche d’une statistique par UUID | 538 ± 560 | 99 ± 19 | 208 | < 0,01 |
| Recherche d’une statistique absente | 637 ± 540 | 102 ± 41 | 208 | < 0,01 |
| Recherche d’une liste par UUID | 4 530 ± 596 | 1 953 ± 3 398 | 0,06 | 216 |
| Recherche d’une liste pour un UUID inconnu | 10 754 ± 1 253 | 16 ± 5 | 24 | < 0,01 |
| Création et destruction d’un profil | 700 ± 108 | 5 420 ± 2 070 | 968 | 2 304 |
| Mise à jour d’un lot à 10 % d’activité | 21 368 ± 16 189 | 6 578 ± 1 833 | 20 800 | 0,09 |

La colonne temps présente le score moyen et la marge JMH à 99,9 %. La
référence directe varie entre les deux campagnes et plusieurs marges sont
larges. Les chiffres de latence restent des estimations pour ces campagnes.
La baisse d’allocation de la recherche unitaire et la hausse d’allocation
de la liste immuable et du cycle de vie apparaissent dans les résultats.

[Rapport HTML autonome](benchmarks/index.html) ·
[Nominal](benchmarks/phase-1/nominal.json) ·
[100 entités](benchmarks/phase-1/scale-100.json) ·
[10 000 entités](benchmarks/phase-1/scale-10000.json) ·
[100 000 entités](benchmarks/phase-1/scale-100000.json)
