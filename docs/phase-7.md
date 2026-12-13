# Phase 7 — Événements et concurrence

Version `2.0.0-beta.2`, après la phase 6 (`adfa1df`). [Rapport comparatif](benchmarks/index.html) · [Pistes d’amélioration](observations.md).

## Écouter les changements

```java
try (var world = HeraclesContext.create()) {
    world.register(new ResourceStatistic("health", 100, 0, 100));
    world.freeze();
    var hp = world.registry().doubleKey("health");
    var id = UUID.randomUUID();
    var hero = world.attach(() -> id);
    world.add(hero, hp);
    world.onError(Throwable::printStackTrace);
    try (var subscription = world.onThreshold(hp, 25, event ->
            System.out.println(event.rising() ? "Retour à 25 ou plus" : "Sous 25"))) {
        world.batch(NotificationMode.FINAL, () -> {
            world.consume(hero, hp, 80);
            world.restore(hero, hp, 10);
        });
    }
}
```

- `world.on(Type.class, callback)` écoute un type sur toutes les clés. Ajouter une clé avant le callback pour cibler une statistique. `StatisticEvent.class` reçoit tous les types. `Subscription.close()` retire l’abonnement. Les abonnés au type concret précèdent les abonnés généraux, dans l’ordre d’inscription de chaque liste.
- `@StatisticListener(key = "health")` s’applique à une méthode statique `void` prenant un unique événement. L’attribut de clé vide signifie toutes les clés. `RegisterType.LISTENERS` et `ALL` utilisent ClassGraph, vérifient les signatures et résolvent les méthodes au scan. Les clés sont validées à la finalisation. Voir [Observer.java](../src/test/java/fr/olympus/heracles/listenerfixture/Observer.java).
- `EventData` fournit l’UUID du contexte, celui du propriétaire, l’identifiant public de la clé, la cause et le temps de simulation. Les créations et suppressions sont distinctes des changements. Un changement de base et un changement effectif sont deux événements `StatisticChangedEvent` distincts. Pour les valeurs personnalisées, seuls les types immuables simples pris en charge sont transmis. Les champs mutés directement à travers l’API historique ne sont pas observables.
- `onThreshold` enregistre un seuil fini sur une clé numérique. Les deux côtés correspondent à `valeur < seuil` et `valeur >= seuil`. Atteindre le seuil en montant compte comme une transition. Les notifications de minimum et de maximum ne se répètent pas tant que la valeur reste à la limite. Les expirations conservent leur échéance exacte même si un pas en traverse plusieurs.
- `NotificationMode.ALL` conserve chaque transition. `FINAL` fusionne les écritures successives par propriétaire, clé et nature du changement, du premier état au dernier. Un aller-retour à la valeur de départ ne produit aucun changement final. Les franchissements et expirations intermédiaires sont conservés. Une suppression coupe la fusion. Le temps et la cause du dernier changement sont conservés pour une valeur fusionnée.
- Un lot retarde la livraison des événements jusqu’à sa fin. Les opérations déjà validées restent acquises si une opération suivante échoue. Les lots imbriqués sont refusés. Les callbacks voient l’état validé, hors verrou du contexte. Une mutation directe dans un callback est refusée. Une erreur est transmise à `onError` et les autres abonnés continuent à être appelés.

## Commandes depuis d’autres threads

```java
try (var world = HeraclesContext.create(new HeraclesConfiguration(ThreadMode.COMMAND_QUEUE))) {
    world.register(new CounterStatistic("xp", 0));
    world.freeze();
    var id = UUID.randomUUID();
    var player = world.attach(() -> id);
    world.add(player, world.registry().longKey("xp"));
    // Peut provenir d’un autre thread.
    var result = world.submit(new WorldCommand.AddLong(id, "xp", 20));
    // Le propriétaire vide la file même si la simulation est en pause.
    world.update(0);
    long awarded = result.join();
    Object published = world.snapshot(id).values().get("xp");
}
```

- Le thread qui exécute `freeze()` devient propriétaire du monde. Après le gel, les handles vivants, le cache et les mutations sont réservés au propriétaire en `SINGLE_THREAD` (par défaut) et en `COMMAND_QUEUE`. Les instances autonomes historiques créées par `new HeraclesData()` gardent leur accès synchronisé sans exposer de handles modernes.
- Les commandes immuables disponibles couvrent rattachement, détachement, écriture double, addition entière et tentative de consommation. `enqueue` ne crée pas de future. `submit` retourne un `CompletableFuture` terminé lors de l’exécution de la commande, avant la publication de la vue du pas. Le propriétaire ne doit pas bloquer sur une future dont il doit encore exécuter la commande.
- Chaque appel à `update` traite dans l’ordre FIFO le nombre de commandes présentes au début du drainage. Les arrivées suivantes attendent le prochain appel, notamment celles issues des callbacks. Les commandes précèdent la progression temporelle, la publication des vues puis la livraison des événements en mode final. Envelopper `update` dans `batch(ALL, ...)` pour obtenir les transitions exhaustives.
- `snapshot(uuid)` expose la dernière vue immuable publiée à la fin d’un pas, ou `null` en l’absence de vue. Elle couvre les valeurs effectives primitives. Les vues sont publiées indépendamment par UUID. Un propriétaire inchangé conserve sa vue et son horodatage de dernière publication. Il n’y a pas de garantie de lecture atomique simultanée de plusieurs UUID. Les anciennes vues restent stables. La sérialisation des objets personnalisés et la synchronisation différentielle relèvent de la phase 8.
- La fermeture rejette les nouvelles commandes et termine exceptionnellement les futures en attente. Seuls les deux modes obligatoires sont exposés.

## Vérification

73 tests passent sous Java 21 et Java 25.

Les suites `EventTest` et `CommandTest` vérifient le ciblage, les seuils, les lots, les abonnements, les erreurs, le refus de réentrance, les signatures, l’ordre des expirations et l’isolation des vues. Cinq essais font produire 2 000 incréments chacun par quatre threads. Trois essais font traiter chacun 400 couples de rattachement et détachement en parallèle avec des lectures de vues. Les tests de la phase 6 sont rejoués.

```powershell
.\gradlew.bat test :benchmarks:installDist -PjavaVersion=25
.\gradlew.bat test :benchmarks:installDist -PjavaVersion=21
```

## Résultats JMH

Les [tests de notification](benchmarks/phase-7/notification.json) utilisent deux JVM, trois périodes de chauffe et cinq périodes de mesure par JVM, de 300 ms chacune. La même opération écrit huit valeurs successives puis lit la valeur finale. Une écriture sur la clé ciblée peut générer un changement de base et un changement effectif. Les deux modes de lot préservent les événements intermédiaires de seuil s’ils sont observés.

| Notification | Moyenne ± marge JMH (µs/lot) | Allocation (octets/lot) |
| --- | ---: | ---: |
| Sans abonné | 0,54 ± 0,09 | 0,017 |
| Abonné sur une autre clé | 0,49 ± 0,07 | 0,016 |
| Abonné sur la clé écrite | 10,42 ± 2,40 | 5 639 |
| Lot final | 10,85 ± 2,52 | 6 224 |
| Lot exhaustif | 11,88 ± 4,08 | 5 643 |

Le mode final réduit le nombre de livraisons de 16 à 2 sur ce cas. Il conserve un coût de préparation intermédiaire et ajoute un index pour fusionner les changements. Les marges ne permettent pas de départager les trois temps avec abonné ciblé. L’écart d’allocation entre lot final et lot exhaustif mérite un travail spécifique.

Avant la correction de la publication des vues, le scénario de 32 commandes inclut le drainage et la publication d’une vue. Producteur et consommateur s’exécutent sur le même thread dans ce microbenchmark. L’essai utilise des commandes déjà construites. Sans future, le lot coûte 12,37 ± 4,76 µs et 2 081 octets. Avec futures, le lot coûte 11,27 ± 3,37 µs et 2 845 octets. La différence d’allocation est d’environ 24 octets par future. Ces temps ne mesurent pas la contention des producteurs.

### Publication sélective des vues

| Pas à vide avec 1 000 entités et la file activée | Temps moyen ± marge JMH | Allocation par pas |
| --- | ---: | ---: |
| Avant la correction | 884 ± 353 µs | 340 994 octets |
| Après la correction | 30,7 ± 1,8 ns | Près de 0 octet |

Ce scénario démarre après publication d’une première vue. Les entités restent au repos pendant la mesure. Avec la file activée, le moteur réutilise la vue de chaque entité inchangée et publie celles des entités modifiées. La campagne après correction mesure également 8,38 ± 2,56 µs et 1 872 octets pour 32 commandes sans future, puis 6,85 ± 1,33 µs et 2 640 octets avec futures. [Mesures initiales](benchmarks/phase-7/publication.json) · [Mesures après correction](benchmarks/phase-7/incremental.json)
