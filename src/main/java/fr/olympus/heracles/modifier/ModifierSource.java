package fr.olympus.heracles.modifier;

public record ModifierSource(String id) {
    public ModifierSource {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Invalid modifier source");
    }
}
