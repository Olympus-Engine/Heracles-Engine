package fr.olympus.heracles.modifier;

import java.lang.annotation.*;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface ModifierAnnotation {
    String id();
}
