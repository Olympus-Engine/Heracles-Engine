package fr.olympus.heracles.assignment;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface StatisticProfileAnnotation {
    String id();
}
