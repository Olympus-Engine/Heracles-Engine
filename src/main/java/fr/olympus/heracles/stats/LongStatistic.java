package fr.olympus.heracles.stats;

public non-sealed class LongStatistic extends StatisticDefinition<Long> {
    private final long initial;

    public LongStatistic(String id, long initial) {
        super(id, Long.class);
        this.initial = initial;
    }

    public final Long initial() { return initial; }

    public void validate(long value) {}
}
