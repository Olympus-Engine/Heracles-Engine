package fr.olympus.heracles.stats;

import java.util.Objects;

public class CounterStatistic extends LongStatistic {
    public enum Overflow { THROW, SATURATE }
    private final long min, max, increment, decrement;
    private final Overflow overflow;

    public CounterStatistic(String id, long initial) {
        this(id, initial, Long.MIN_VALUE, Long.MAX_VALUE, 1, 1, Overflow.THROW);
    }

    public CounterStatistic(String id, long initial, long min, long max,
                            long increment, long decrement, Overflow overflow) {
        super(id, initial);
        if (min > max || increment <= 0 || decrement <= 0)
            throw new IllegalArgumentException("Invalid counter bounds or step: " + id);
        this.min = min;
        this.max = max;
        this.increment = increment;
        this.decrement = decrement;
        this.overflow = Objects.requireNonNull(overflow);
        validate(initial);
    }

    @Override public final long minimum() { return min; }
    @Override public final long maximum() { return max; }
    @Override public final void validate(long value) {
        if (value < min || value > max) throw new ArithmeticException("Counter out of range: " + id());
    }
    public final long step(boolean up) { return up ? increment : -decrement; }
    public final long add(long value, long delta) {
        if (overflow == Overflow.THROW) return Math.addExact(value, delta);
        try {
            return Math.clamp(Math.addExact(value, delta), min, max);
        } catch (ArithmeticException overflow) {
            return delta < 0 ? min : max;
        }
    }
}
