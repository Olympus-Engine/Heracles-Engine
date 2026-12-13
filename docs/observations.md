# Points à approfondir au-delà de la feuille de route

Ces pistes proviennent des mesures ou de l’examen du code. Elles ne constituent pas des engagements de version.

## Phase 6

- **Mesurer la latence de queue lors des compactages.** Le renouvellement d’une échéance alloue environ 609 octets au seuil de 64, et le passage à 256 change peu cette moyenne. Un essai avec plusieurs milliers de délais décalés et des rafales synchronisées permettrait de comparer les percentiles p95 et p99 des pas, la taille maximale de la file et le temps de compactage. Le benchmark actuel ne mesure pas ces percentiles.
- **Réduire le travail par entité lorsque plusieurs valeurs évoluent.** Une seule ressource active par entité donne environ 69 ns par tâche à 10 entités et 103 ns à 1 000. Le gestionnaire réévalue toutes les règles temporelles de l’entité à chaque écriture. Tester 1, 8 et 32 ressources actives sur le même propriétaire avant de choisir un index par dépendance. Le test actuel ne permet pas d’attribuer l’écart à ce parcours.
- **Définir une reprise après erreur de simulation.** Une exception dans une formule peut survenir après la progression d’autres entités. Prévoir un test d’injection d’erreur au milieu d’un segment et préciser si le jeu souhaite suspendre le monde ou isoler l’entité fautive avant d’ajouter une politique de reprise.
