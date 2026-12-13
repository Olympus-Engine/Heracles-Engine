# Optimisations à étudier après Heracles 2.0

Les priorités ci-dessous partent des [mesures JMH](benchmarks/README.md) et des [observations des phases précédentes](observations.md). Les temps mesurés sur le poste de référence varient fortement selon les JVM. Les chiffres d’allocation identifient les opérations à examiner. La phase 10 ne change pas le backend de stockage.

## Priorité 1 · Coûts déjà observés

| Chantier | Point de départ | Expérience à mener | Garanties à conserver |
| --- | --- | --- | --- |
| Stockage compact par profil | Environ 8,2 Ko retenus par entité avec cinq valeurs présentes sur 1 000 définitions | Prototyper des tableaux par profil ou des slots compacts sur 10, 100 et 1 000 définitions. Mesurer le heap retenu, lecture/écriture et coût d’un changement de profil. | Identifiants publics stables, handle valide jusqu’au détachement, présence et réaffectation correctes |
| Notifications et lots | Huit écritures ciblées allouent environ 6,2 Ko avec livraison finale | Tester un journal de premières et dernières valeurs et des abonnements indexés par clé et type. Ajouter des scénarios de seuil, dépendance et expiration. | Même ordre observable, franchissements conservés, erreurs isolées et callbacks après validation |
| Codec HERC | Après optimisation, environ 309 Ko alloués à l’encodage et 428 Ko au décodage de 100 entités | Réutiliser les tampons d’identifiants, mesurer encodage sur flux et lecture bornée sans copie des gros payloads, comparer tri et déduplication locale. | Compatibilité octet par octet du v1, encodage UTF-8 strict, limites et rejet des entrées invalides |
| Réplication et changements composés | Environ 888 octets pour une écriture primitive suivie d’un delta, mais capture entière en présence de capacités et changements complexes | Suivre les sorties réellement modifiées par dépendance. Mesurer plusieurs lecteurs, profils et fréquences d’acquittement. Tester un codec de delta avec dictionnaire de session séparé. | Tombstones, génération et révisions par lecteur, repli vers une image complète, cohérence après échec |
| File de commandes | Sur un lot de 128 commandes, p99 d’environ 455 µs à un producteur et 660 µs à quatre | Séparer admission, réveil, drainage et visibilité dans la vue. Tester une file bornée, un budget de traitement par pas et une politique de refus sous surcharge. | FIFO dans le périmètre documenté, futures complétées, fermeture prévisible, aucun verrou pendant les callbacks |
| Expirations et rafales | Renouvellement d’effets sensible au seuil de compactage, résultats de latence variables | Mesurer p95/p99 et mémoire de la file avec des milliers de renouvellements, des échéances synchronisées et des détachements actifs. | Temps logique déterministe et absence d’effets fantômes après réutilisation d’un UUID |

## Priorité 2 · Prototypes conditionnels

- **Intégrer les tâches par entité.** Tester la simulation avec plusieurs ressources et attributs temporels actifs sur un même propriétaire. Comparer les lectures de taux partagées et la réconciliation ciblée par dépendance aux traversées répétées. Valider le résultat quand une échéance coupe le pas.
- **Réduire le travail sur les valeurs inchangées.** Évaluer une vérification d’égalité pour les écritures répétées et les ajouts sans effet. Préserver les politiques de validation et les comportements des types personnalisés. Compter les calculs dérivés, publications de vues et appels de listeners évités.
- **Éviter de recopier un conteneur entier pour une petite transaction.** Comparer le staging actuel à un journal compact lors des paiements de ressources ou des ajustements de capacité. Tester l’échec en milieu de mutation et le retour à l’état initial.
- **Regrouper les entités en chunks et évaluer un stockage par colonne.** Envisager ce backend pour des mises à jour massives de la même clé. Étudier parcours de cache, coût des mutations de profil, coût d’une recherche UUID et stabilité des handles. Ne conserver les deux backends que si des workloads se répartissent clairement entre eux.
- **Maintenir un index inversé à la demande.** Le réserver aux systèmes qui cherchent régulièrement tous les porteurs d’une statistique rare. Comparer traversée des entités actives, coût mémoire de l’index et maintenance sur ajout, retrait et réconciliation.
- **Évaluer des agrégats incrémentaux de modificateurs.** Mesurer les listes de 1, 10, 100 et 1 000 effets, puis comparer insertion, retrait par source, clamps contradictoires et invalidation. Conserver l’ordre déterministe des calculs et les décisions de cumul.
- **Comparer une roue d’échéances à la file de priorité.** L’étudier seulement si le coût d’ordonnancement domine à des échelles représentatives. Varier durée, distribution et fréquence de renouvellement. Toute discrétisation éventuelle doit être un contrat explicite du backend.
- **Réduire le coût de la découverte d’annotations.** Mesurer ClassGraph sur un projet Olympus représentatif avec plusieurs JAR. Comparer scan réduit, cache de définitions et index généré à la compilation. Préserver la découverte des plugins chargés à l’exécution.
- **Paralléliser les traitements indépendants après profilage.** Identifier des lots sans dépendance d’état entre entités puis mesurer le coût de transfert et la fusion déterministe. Garder la sémantique du thread propriétaire et les événements observables.
- **Évaluer la persistance en flux.** Mesurer les très gros mondes en bloc et par entité. Définir les limites par enregistrement, la récupération après erreur, les checksums si nécessaires et le contrat de lecture en présence d’une coupure. La durabilité physique reste à la charge de l’application.
- **Mesurer l’activation partielle des vues de lecture.** Comparer un abonnement explicite par lecteur, la publication des seuls possesseurs modifiés et une projection par clé. Garder des vues immuables et la notion de dernier pas publié.
- **Évaluer le démarrage et le coût mémoire du registre.** Relever le nombre de définitions, règles, sélecteurs et profils. Chercher des structures partagées pour de nombreux mondes à registre identique sans rendre les clés interchangeables entre contextes.

## Mesurer avant de modifier

1. Créer un scénario reproductible à partir d’une sauvegarde réelle et un cas synthétique isolant le coût. Couvrir nominal, p95/p99, mémoire retenue et pression GC.
2. Alterner version de référence et variante sur le même poste, la même JVM et le même protocole. Conserver les données de chaque fork. La durée d’un pas et les allocations sont deux résultats séparés.
3. Vérifier les invariants avec des tests différentiels ou des séquences déterministes. Inclure les erreurs, les collisions de capacité, le cache, le réattachement et les lecteurs en retard.
4. Si le coût est déplacé vers un autre chemin, mesurer ce chemin et définir avec le jeu le budget acceptable. Les seuils de CI nécessitent une machine de référence et un historique de bruit.
5. Conserver la variante seulement si la charge réelle bénéficie du changement et si la maintenance supplémentaire est justifiée.

Les tests en jeu restent le meilleur moyen de valider la densité réelle des profils, le débit de commandes, la taille des sauvegardes et les budgets de simulation.
