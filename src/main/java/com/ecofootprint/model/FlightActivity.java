package com.ecofootprint.model;

import com.ecofootprint.exception.InvalidActivityException;

import java.time.LocalDate;

/**
 * [Unit II - Multilevel inheritance]  Activity  ->  TravelActivity  ->  FlightActivity
 *
 * A flight is still travel, but aircraft emissions released high in the
 * atmosphere warm the planet roughly 1.9x more than the CO2 alone. So this
 * class OVERRIDES calculateEmission() and re-uses the parent's result through
 * super.calculateEmission().
 *
 * It is declared FINAL: there is no reason to create a further subclass of it.
 */
public final class FlightActivity extends TravelActivity {

    public FlightActivity(String username, LocalDate date, String type, double km)
            throws InvalidActivityException {
        super(username, date, type, km);
    }

    @Override
    public double calculateEmission() {
        // [super keyword] call the overridden method of the parent class
        return round(super.calculateEmission() * EmissionFactors.RADIATIVE_FORCING);
    }

    @Override
    public String describe() {
        return "Flew " + trim(quantity) + " km (" + factor.label() + ", incl. high-altitude effect)";
    }
}
