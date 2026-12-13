package fr.olympus.heracles.stats;

public non-sealed class DoubleStatistic extends StatisticDefinition<Double> {
    private final double initial;

    public DoubleStatistic(String id, double initial) {
        super(id, Double.class);
        this.initial = initial;
    }

    public final Double initial() { return initial; }

    public void validate(double value) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException("Non-finite " + id());
    }
}
