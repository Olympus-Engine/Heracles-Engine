package fr.olympus.heracles.stats;

public non-sealed class BooleanStatistic extends StatisticDefinition<Boolean> {
    private final boolean initial;

    protected BooleanStatistic(boolean initial) {
        super(Boolean.class);
        this.initial = initial;
    }

    public BooleanStatistic(String id, boolean initial) {
        super(id, Boolean.class);
        this.initial = initial;
    }

    public final Boolean initial() { return initial; }

    public void validate(boolean value) {}
}
