package com.ecofootprint.service;

/**
 * Reference values used to judge a footprint (kg CO2e per person per day).
 * Annual figures / 365. Sources: Our World in Data / Global Carbon Project
 * (per-capita CO2, 2023) and UNEP Emissions Gap Report (1.5 degC target).
 */
public final class Benchmarks {

    private Benchmarks() {
    }

    public static final double INDIA_AVERAGE = 5.5;      // ~2.0 t/year
    public static final double SUSTAINABLE_TARGET = 6.3; // ~2.3 t/year
    public static final double WORLD_AVERAGE = 12.9;     // ~4.7 t/year
    public static final double USA_AVERAGE = 39.0;       // ~14.3 t/year

    /** A mature tree absorbs about 21 kg of CO2 per year. */
    public static final double TREE_KG_PER_YEAR = 21.0;
}
