# Getting started

Heracles needs Java 21 or later. Run the wrapper from the repository root. [Gradle build](../build.gradle)

```powershell
.\gradlew.bat build :examples:runLifecycle :examples:run generateTrialBundle -PjavaVersion=21
```

On Linux or macOS, use `./gradlew` in place of `.\gradlew.bat`. Use `-PjavaVersion=25` to validate with JDK 25. The application examples exercise profile assignment, modifiers, resources, dependencies, world isolation, snapshot restoration, and consumer-side Olympus integration.

## Test in your project

`generateTrialBundle` creates `build/libs/Heracles-Engine-2.0.0-rc.2-trial.zip`. Unzip it as a local Maven-layout repository. In a separate Gradle project, specify the extracted root. Maven Central resolves the ClassGraph runtime dependency.

```groovy
repositories {
    maven { url = uri('C:/path/to/extracted-trial') }
    mavenCentral()
}

dependencies {
    implementation 'fr.olympus-engine:Heracles-Engine:2.0.0-rc.2'
}

java {
    toolchain { languageVersion = JavaLanguageVersion.of(21) }
}
```

An extracted repository starts with `fr/olympus-engine/Heracles-Engine/2.0.0-rc.2/`. If using the JAR directly, put `io.github.classgraph:classgraph:4.8.184` on the runtime classpath. Source and Javadoc JARs are bundled alongside the binaries. The historical Central release uses `fr.olympus-engine:Heracles-Engine:1.2.0`. [Historical Maven listing](https://mvnrepository.com/artifact/fr.olympus-engine/Heracles-Engine/1.2.0)

## Create an entity and read its statistics

```java
import fr.olympus.heracles.HeraclesContext;
import fr.olympus.heracles.stats.DoubleStatistic;
import fr.olympus.heracles.stats.Statable;
import java.util.UUID;

class Game {
    public static void main(String[] args) {
        UUID id = UUID.randomUUID();
        Statable player = () -> id;
        try (var world = HeraclesContext.create()) {
            world.register(new DoubleStatistic("power", 10));
            world.freeze();

            var power = world.registry().doubleKey("power");
            var entity = world.attach(player);
            world.add(entity, power);
            world.setBaseDouble(entity, power, 12);
            System.out.println(world.getDouble(entity, power));
            world.detach(id);
        }
    }
}
```

Create one context per independent simulation. Cache its keys after `freeze()`. Retain the same `Statable` instance while an entity is attached. For an entity with several starting statistics, put the keys in a profile and supply its ID to `attach`. [Entity lifecycle and profiles](Definitions-and-Profiles.md)

The runnable lifecycle example shows a snapshot restored into a separate world with a different clock. The Olympus example shows all four integration boundaries. [Lifecycle example source](../examples/src/main/java/fr/olympus/heracles/examples/LifecycleExample.java) · [Olympus example source](../examples/src/main/java/fr/olympus/heracles/examples/OlympusIntegration.java)
