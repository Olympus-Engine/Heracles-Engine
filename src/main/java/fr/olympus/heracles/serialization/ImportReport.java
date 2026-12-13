package fr.olympus.heracles.serialization;

import java.util.*;

public record ImportReport(List<UUID> published, List<Issue> ignored) {
    public ImportReport {
        published = List.copyOf(published);
        ignored = List.copyOf(ignored);
    }

    public record Issue(UUID owner, String entry, String message) {}
}
