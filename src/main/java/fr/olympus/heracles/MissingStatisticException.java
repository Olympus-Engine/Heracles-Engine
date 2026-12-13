package fr.olympus.heracles;

public final class MissingStatisticException extends IllegalStateException {
    MissingStatisticException(String id) {
        super("Statistic not assigned: " + id);
    }
}
