package fr.olympus.heracles.event;

public interface Subscription extends AutoCloseable {
    @Override void close();
}
