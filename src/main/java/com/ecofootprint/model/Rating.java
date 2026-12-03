package com.ecofootprint.model;

/**
 * Verdict for a day's footprint. Thresholds in kg CO2e per day.
 * 6.3 kg/day = ~2.3 tonnes/year, the per-person level consistent with the
 * 1.5 degC pathway for 2030 (UNEP Emissions Gap reports).
 */
public enum Rating {
    EXCELLENT(3.0, "Excellent", "#1a7f37", "Well below sustainable levels. Keep it up!"),
    GOOD(6.3, "Good", "#4c9a2a", "Within the 1.5 degC sustainable budget."),
    MODERATE(10.0, "Moderate", "#c99a06", "Above the sustainable target, but below the world average."),
    HIGH(15.0, "High", "#d1561c", "Higher than the world average. Look at the tips below."),
    VERY_HIGH(Double.MAX_VALUE, "Very High", "#b3261e", "Far above sustainable levels. Big savings are possible.");

    private final double upperLimit;
    private final String label;
    private final String color;
    private final String message;

    Rating(double upperLimit, String label, String color, String message) {
        this.upperLimit = upperLimit;
        this.label = label;
        this.color = color;
        this.message = message;
    }

    /** Overall verdict: GOOD or EXCELLENT counts as "good", the rest as "bad". */
    public boolean isGood() {
        return this == EXCELLENT || this == GOOD;
    }

    public static Rating forDailyKg(double kgPerDay) {
        for (Rating r : values()) {
            if (kgPerDay <= r.upperLimit) {
                return r;
            }
        }
        return VERY_HIGH;
    }

    public double getUpperLimit() { return upperLimit; }
    public String getLabel() { return label; }
    public String getColor() { return color; }
    public String getMessage() { return message; }
}
