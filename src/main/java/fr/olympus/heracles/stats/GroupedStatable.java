package fr.olympus.heracles.stats;

import java.util.Set;

public interface GroupedStatable extends Statable {
    Set<String> groups();
}
