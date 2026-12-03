package com.ecofootprint.model;

import com.ecofootprint.exception.InvalidActivityException;

import java.time.LocalDate;

/**
 * Purchases. Buying second-hand avoids most of the manufacturing emissions,
 * so a second-hand item is counted at 20% of a new one.
 */
public class ShoppingActivity extends Activity {

    private static final double SECOND_HAND_FACTOR = 0.20;
    private final boolean secondHand;

    public ShoppingActivity(String username, LocalDate date, String item, double count)
            throws InvalidActivityException {
        this(username, date, item, count, false);
    }

    public ShoppingActivity(String username, LocalDate date, String item, double count,
                            boolean secondHand) throws InvalidActivityException {
        super(username, date, item, count);
        this.secondHand = secondHand;
    }

    @Override
    public Category getCategory() {
        return Category.SHOPPING;
    }

    @Override
    public double calculateEmission() {
        double base = super.calculateEmission();
        return secondHand ? round(base * SECOND_HAND_FACTOR) : base;
    }

    public boolean isSecondHand() {
        return secondHand;
    }

    @Override
    public String describe() {
        return "Bought " + super.describe() + (secondHand ? " (second-hand)" : "");
    }
}
