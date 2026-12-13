package fr.olympus.heracles.stats;

/** Linear evolution in simulation seconds. Scheduling is owned by the simulation. */
public class TemporalStatistic extends DoubleStatistic {
    private final double rate;

    public TemporalStatistic(String id, double initial, double ratePerSecond) {
        super(id, initial);
        if (!Double.isFinite(ratePerSecond)) throw new IllegalArgumentException("Invalid temporal rate");
        rate = ratePerSecond;
    }

    public final double ratePerSecond() { return rate; }
}
