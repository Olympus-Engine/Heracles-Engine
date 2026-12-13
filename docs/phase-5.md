# Phase 5 — Dépendances, ressources et cache

Version `2.0.0-alpha.5` sur la base de `566b04e`. [Rapport comparatif hors ligne](benchmarks/index.html).

## Exemple

```java
try (var world = HeraclesContext.create()) {
    world.register(new DoubleStatistic("vitality", 5));
    world.register(new CounterStatistic("level", 2));
    world.register(new DerivedStatistic("maxHealth", Set.of("vitality", "level"),
            c -> 100 + c.getDouble("vitality") * 10 + c.getLong("level") * 5, true));
    world.register(new ResourceStatistic("health", 160, 0, "maxHealth"));
    world.register(new ResourceStatistic("mana", 50, 0, 50));
    world.freeze();

    var id = UUID.randomUUID();
    var hero = world.attach(() -> id);
    var registry = world.registry();
    var health = registry.doubleKey("health");
    var mana = registry.doubleKey("mana");
    world.add(hero, registry.doubleKey("vitality"));
    world.add(hero, registry.longKey("level"));
    world.add(hero, registry.doubleKey("maxHealth"));
    world.add(hero, health);
    world.add(hero, mana);

    boolean paid = world.tryConsume(hero, Map.of(health, 10.0, mana, 20.0));
    // Après paiement, il reste 150 points de vie et 30 points de mana.
    world.setBaseDouble(hero, registry.doubleKey("vitality"), 1);
    // La capacité passe à 120. Les points de vie sont immédiatement ramenés à 120.
    double current = world.getDouble(hero, health);
    double max = world.capacity(hero, health);
}
```

## Formules

- `DerivedStatistic` produit un double. `StatisticCalculator` déclare sa formule via une fonction pure. `CalculationContext` permet la lecture de doubles et d’entiers longs, de base ou effectifs, et de booléens. Les entrées personnalisées ou historiques sont exclues car leurs mutations internes ne sont pas observables.
- Au gel du registre, `DependencyGraph` résout les identifiants en clés, vérifie les références et détecte les cycles en indiquant le chemin. Les formules ne peuvent lire que les entrées déclarées et ne doivent conserver aucune référence au contexte de calcul. L’accès direct au monde en cours de calcul est bloqué pour les opérations de lecture et d’écriture de valeurs. Le jeu reste responsable de la pureté du code externe.
- **Les dépendances doivent être attribuées explicitement.** Dans un profil, inscrire les formules dans les clés sans valeur et inclure leurs entrées. L’ordre de déclaration est libre. L’absence d’une entrée annule le rattachement ou la réconciliation. Pour un ajout manuel, ajouter d’abord les entrées. Pour le retrait, supprimer d’abord les sorties.
- Les bases calculées sont en lecture seule. Par défaut, les modificateurs sont refusés sur une formule. Le dernier argument `true` autorise les effets sur la sortie calculée. Les lectures de base ignorent ces effets. Les écritures et les changements de modificateurs invalident les dépendants, y compris les formules qui lisent la base.
- `CalculationCache` est créé à l’attribution d’une formule ou d’une ressource. La valeur calculée utilise le tableau primitif existant. Une file réutilisable et un jeu de bits évitent de visiter deux fois la même sortie lors de la propagation. La première lecture recalcule les entrées nécessaires. Une exception ou un résultat non fini laisse la formule invalide. Pour une entrée externe que le moteur ne peut observer, appeler `invalidateDerived` sur chaque entité concernée.
- `WorldCalculations` réconcilie les capacités dans l’ordre des dépendances dès la mutation. Les changements susceptibles de modifier une capacité utilisent une copie temporaire de l’état du conteneur. Un échec conserve les anciennes valeurs, les modificateurs et le cache. Cette protection a un coût proportionnel à la taille du conteneur. Les effets externes du code utilisateur ne sont pas annulables.

## Ressources, compteurs et temps

Les ressources ont un minimum et une capacité fixe ou fournie par une clé double effective. Les montants doivent être finis et positifs ou nuls. `setCurrent` et `restore` bornent le résultat. `tryConsume` retourne faux si la réserve disponible est insuffisante. `consume` lève une exception dans ce cas. Pour plusieurs coûts, utiliser `tryConsume(handle, Map<DoubleKey, Double>)` qui valide l’ensemble avant de publier les nouvelles valeurs. Un effet doit viser la capacité, jamais la quantité actuelle.

| Politique de capacité | Effet lorsque la capacité change |
| --- | --- |
| `KEEP_CURRENT_CLAMPED` par défaut | Préserve la quantité et borne l’excédent. Une hausse ne rend pas les points perdus. |
| `KEEP_RATIO` | Préserve la proportion entre minimum et maximum. Une plage initiale vide repart du minimum. |
| `FILL` | Remplit jusqu’au nouveau maximum. |
| `CapacityPolicy` personnalisée | Reçoit la quantité, le minimum et les deux capacités. Le résultat doit être fini et sera borné. |

`CounterStatistic` permet deux pas positifs distincts pour `increment` et `decrement`. L’arithmétique via `addLong` utilise `THROW` par défaut ou `SATURATE` aux limites. Une affectation directe hors bornes est rejetée. Les compteurs ne nécessitent aucune horloge.

`TemporalStatistic` déclare un taux linéaire par seconde. `ResourceStatistic` accepte un taux de régénération fixe facultatif. Le stockage de la valeur courante appartient à l’entité. L’ordonnancement relève de la phase 6 et les notifications de seuil de la phase 7.

## Vérification

Les tests de `CalculationTest` complètent la suite existante. Ils couvrent les graphes en chaîne et en diamant, les cycles, les accès non déclarés, les erreurs, les profils incompatibles, les seuils, l’isolation, les capacités en cascade, les effets, les coûts multiples et les limites des compteurs.

Les **44 tests** passent sur les deux versions de Java. Commandes utilisées depuis la racine du dépôt sous PowerShell.

```powershell
.\gradlew.bat test :benchmarks:installDist -PjavaVersion=25
.\gradlew.bat test :benchmarks:installDist -PjavaVersion=21
```

## Mesures JMH

Les [commandes et le comparatif](benchmarks/README.md) couvrent les 32 configurations de phase 5. Les sept fichiers de cette phase sont dans [benchmarks/phase-5](benchmarks/phase-5/). Le test de lecture dérivée utilise quatre formules dans les deux graphes. Un taux d’invalidation de 10 % signifie qu’une opération sur dix inclut la modification de l’entrée. Le coût inclut donc la propagation et le recalcul.

Les 23 configurations communes avec la phase 4 mesurent les recherches, les accès typés, les profils et les modificateurs sans formule. Le cycle de rattachement avec cache alloue environ 872 octets contre 864 en phase 4. La réconciliation passe de 344 à 408 octets. L’état supplémentaire et la copie transactionnelle méritent un suivi en phase 9. Les temps sont dispersés et ne démontrent pas à eux seuls un changement de vitesse.

### Coût du recalcul

Temps moyens en ns/op du [premier protocole](benchmarks/phase-5/derived.json), avec une JVM et cinq itérations de mesure. Chaque colonne contient la part de lectures précédées d’une écriture.

| Graphe | 0 % | 10 % | 100 % |
| --- | ---: | ---: | ---: |
| Chaîne | 16,54 | 83,80 | 1 219,35 |
| Diamant | 10,52 | 120,60 | 269,99 |

La chaîne à 100 % a produit une itération à 3 259 ns et une marge JMH de ± 4 419 ns sur la moyenne. Le [contrôle sur deux JVM avec dix mesures chacune](benchmarks/phase-5/derived_long.json) donne **615,76 ± 109,53 ns/op**. Les deux séries restent séparées dans le rapport. Ces essais ne permettent pas de conclure qu’un graphe est intrinsèquement plus rapide que l’autre.

Les vues de lecture sont réutilisées par formule et par monde, uniquement pendant l’évaluation active. Le profileur GC mesure moins de 0,001 octet par lecture en cache et moins de 0,02 octet par opération avec recalcul complet. Les [transactions de ressources](benchmarks/phase-5/resource.json) allouent environ 312 octets par opération sur cette petite entité. La modification de capacité avec maintien du ratio coûte 433 ± 135 ns. La consommation simultanée de deux ressources, restaurations comprises, coûte 385 ± 154 ns.
