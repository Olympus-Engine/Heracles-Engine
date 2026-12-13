package fr.olympus.heracles.stats;

public non-sealed class LongStatistic extends StatisticDefinition<Long> {
    private final long initial;

    protected LongStatistic(long initial) {
        super(Long.class);
        this.initial = initial;
    }

    public LongStatistic(String id, long initial) {
        super(id, Long.class);
        this.initial = initial;
    }

    public final Long initial() { return initial; }

    public long minimum() { return Long.MIN_VALUE; }
    public long maximum() { return Long.MAX_VALUE; }

    public void validate(long value) {}
}
