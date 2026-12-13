# Points à approfondir au-delà de la feuille de route

## Phase 8

- **Réduire les allocations du codec HERC.** Un lot de 100 entités de 16 valeurs alloue environ 1 Mo à l’encodage et 981 Ko au décodage. Le codec crée des tampons par entrée. Mesurer un encodage direct sur flux et un lecteur borné par longueur avant de modifier le format.
- **Mesurer la granularité du suivi des deltas.** L’export avec une seule clé modifiée alloue 4 824 octets dans le scénario de 16 clés. Le moteur compare l’image de l’entité lors de l’export. Comparer ce coût à un suivi par clé alimenté lors des écritures, sur des registres plus larges et avec plusieurs fréquences d’acquittement.

Ces pistes proviennent des mesures ou de l’examen du code. Elles ne constituent pas des engagements de version.

## Phase 6

- **Mesurer la latence de queue lors des compactages.** Le renouvellement d’une échéance alloue environ 609 octets au seuil de 64, et le passage à 256 change peu cette moyenne. Un essai avec plusieurs milliers de délais décalés et des rafales synchronisées permettrait de comparer les percentiles p95 et p99 des pas, la taille maximale de la file et le temps de compactage. Le benchmark actuel ne mesure pas ces percentiles.
- **Réduire le travail par entité lorsque plusieurs valeurs évoluent.** Une seule ressource active par entité donne environ 69 ns par tâche à 10 entités et 103 ns à 1 000. Le gestionnaire réévalue toutes les règles temporelles de l’entité à chaque écriture. Tester 1, 8 et 32 ressources actives sur le même propriétaire avant de choisir un index par dépendance. Le test actuel ne permet pas d’attribuer l’écart à ce parcours.
- **Définir une reprise après erreur de simulation.** Une exception dans une formule peut survenir après la progression d’autres entités. Prévoir un test d’injection d’erreur au milieu d’un segment et préciser si le jeu souhaite suspendre le monde ou isoler l’entité fautive avant d’ajouter une politique de reprise.

## Phase 7

- **Écarter les valeurs intermédiaires inutiles avant de construire les notifications.** Sur huit écritures ciblées, le mode final ne livre que deux changements mais alloue 6 224 octets, contre 5 643 en mode exhaustif. Les deux états de chaque clé écoutée sont actuellement échantillonnés avant et après chaque écriture. Une piste consiste à conserver uniquement la première valeur et la dernière dans un lot final quand aucun seuil ni effet intermédiaire n’est observé. Vérifier le gain sur 1, 16 et 256 clés avec des dépendances en diamant.
- **Éviter une croissance sans limite de la file de commandes.** Les tests concurrents vérifient l’ordre et la conservation des requêtes. Ils ne couvrent pas un producteur durablement plus rapide que la simulation. Mesurer la longueur maximale, la latence en nombre de pas et les p95/p99 avant de choisir un budget par pas et une stratégie explicite de refus. Tester séparément le coût des futures et celui des callbacks de fin de commande.
- **Contrôler la variabilité de la machine.** Les premières campagnes donnent 103 et 347 µs par pas à 1 000 tâches. Le contrôle alterné donne 492 puis 337 µs en phase 6, et 402 puis 546 µs en phase 7. Le classement s’inverse entre les deux paires. Ces essais ne permettent pas d’attribuer un facteur de ralentissement au changement de version. Les prochains essais devraient consigner fréquence CPU, état thermique et charge concurrente, puis comparer plusieurs paires alternées sur un poste dédié.
- **Vérifier la publication sur une population partiellement modifiée.** La première implémentation reconstruisait la vue de chaque entité même au repos. La correction suit les propriétaires modifiés. Le prochain essai utile croise le nombre de clés et le pourcentage d’entités dont l’état change réellement. Il faut aussi tester le cas où le jeu réécrit continuellement une valeur identique.

## Phase 9

- **Comparer un backend compact aux tableaux denses.** Les trois JVM placent l’estimation médiane autour de 8,2 Ko retenus par entité pour 1 000 définitions et seulement cinq valeurs. Le test de cycle de vie alloue 8 352 octets par opération sur la même densité. Un prototype devrait couvrir les migrations de profil, les lectures et la stabilité des handles.
- **Isoler l’attente dans la file et le réveil des producteurs.** Le p99 d’un lot de 128 commandes vaut environ 455 µs avec un producteur et 660 µs avec quatre sur ce poste. Les barrières et le drainage contribuent ensemble à ce coût. Mesurer la latence de chaque commande sur plusieurs pas avant d’introduire une limite ou un budget par pas.
- **Rejouer les écritures qui déclenchent un changement de capacité.** Le nouveau chemin des deltas accélère les écritures primitives indépendantes. Les entités dont une capacité dépend d’autres valeurs comparent encore une image entière. Mesurer le coût réel sous des profils composés avant d’étendre le suivi ciblé.
