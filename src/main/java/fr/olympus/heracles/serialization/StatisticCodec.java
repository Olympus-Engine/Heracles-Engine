package fr.olympus.heracles.serialization;

/** Codec for one registered custom statistic. Payloads are opaque to the engine. */
public interface StatisticCodec<T> {
    String id();
    byte[] encode(T value);
    T decode(byte[] payload);
}
