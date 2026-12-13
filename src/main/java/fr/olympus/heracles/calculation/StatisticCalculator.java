package fr.olympus.heracles.calculation;

/** A pure formula over explicitly declared inputs. */
@FunctionalInterface
public interface StatisticCalculator {
    double calculate(CalculationContext inputs);
}
