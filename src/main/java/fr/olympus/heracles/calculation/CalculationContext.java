package fr.olympus.heracles.calculation;

/** Scoped read-only view. Inputs must be declared by the formula. */
public interface CalculationContext {
    double getDouble(String id);
    double getBaseDouble(String id);
    long getLong(String id);
    long getBaseLong(String id);
    boolean getBoolean(String id);
}
