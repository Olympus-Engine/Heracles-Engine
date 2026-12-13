package fr.olympus.heracles.stats;

public non-sealed class DoubleStatistic extends StatisticDefinition<Double> {
    private final double initial;

    protected DoubleStatistic(double initial) {
        super(Double.class);
        this.initial = initial;
    }

    public DoubleStatistic(String id, double initial) {
        super(id, Double.class);
        this.initial = initial;
    }

    public final Double initial() { return initial; }

    public double minimum() { return -Double.MAX_VALUE; }
    public double maximum() { return Double.MAX_VALUE; }

    public void validate(double value) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException("Non-finite " + id());
    }
}
