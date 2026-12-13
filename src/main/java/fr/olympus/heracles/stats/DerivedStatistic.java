package fr.olympus.heracles.stats;

import fr.olympus.heracles.calculation.StatisticCalculator;
import java.util.*;

public class DerivedStatistic extends DoubleStatistic {
    private final Set<String> inputs;
    private final StatisticCalculator calculator;
    private final boolean modifiable;

    public DerivedStatistic(String id, Set<String> inputs, StatisticCalculator calculator) {
        this(id, inputs, calculator, false);
    }

    public DerivedStatistic(String id, Set<String> inputs, StatisticCalculator calculator, boolean modifiable) {
        super(id, 0);
        this.inputs = Set.copyOf(inputs);
        this.calculator = Objects.requireNonNull(calculator);
        this.modifiable = modifiable;
    }

    public final Set<String> inputs() { return inputs; }
    public final StatisticCalculator calculator() { return calculator; }
    public final boolean modifiable() { return modifiable; }
}
