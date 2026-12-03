package com.ecofootprint.model;

import com.ecofootprint.exception.InvalidActivityException;

import java.time.LocalDate;

/**
 * Home energy use: electricity, AC, geyser, LPG, generator.
 * Supports splitting the household's usage between people living together.
 */
public class EnergyActivity extends Activity {

    private final int householdSize;

    public EnergyActivity(String username, LocalDate date, String source, double amount)
            throws InvalidActivityException {
        this(username, date, source, amount, 1);
    }

    public EnergyActivity(String username, LocalDate date, String source, double amount,
                          int householdSize) throws InvalidActivityException {
        super(username, date, source, amount);
        if (householdSize < 1 || householdSize > 20) {
            throw new InvalidActivityException("Household size must be between 1 and 20", "household");
        }
        this.householdSize = householdSize;
    }

    @Override
    public Category getCategory() {
        return Category.ENERGY;
    }

    /** [Method overriding] Your share = total / number of people in the house. */
    @Override
    public double calculateEmission() {
        return round(super.calculateEmission() / householdSize);
    }

    public int getHouseholdSize() {
        return householdSize;
    }

    @Override
    public String describe() {
        String share = householdSize > 1 ? " (shared by " + householdSize + ")" : "";
        return "Used " + super.describe() + share;
    }
}
