package com.ecofootprint.model;

import com.ecofootprint.exception.InvalidActivityException;

import java.time.LocalDate;

/**
 * [Unit II - Hierarchical inheritance] Travel, Food, Energy and Shopping all
 * extend the same parent, Activity.
 *
 * Food overrides calculateEmission(): if the user marks the food as locally
 * sourced, transport emissions (~10% of a meal's footprint) are removed.
 */
public class FoodActivity extends Activity {

    private static final double LOCAL_DISCOUNT = 0.90;
    private final boolean locallySourced;

    public FoodActivity(String username, LocalDate date, String mealType, double servings)
            throws InvalidActivityException {
        this(username, date, mealType, servings, false);   // [constructor overloading + this()]
    }

    public FoodActivity(String username, LocalDate date, String mealType, double servings,
                        boolean locallySourced) throws InvalidActivityException {
        super(username, date, mealType, servings);
        this.locallySourced = locallySourced;
    }

    @Override
    public Category getCategory() {
        return Category.FOOD;
    }

    @Override
    public double calculateEmission() {
        double base = super.calculateEmission();
        return locallySourced ? round(base * LOCAL_DISCOUNT) : base;
    }

    public boolean isLocallySourced() {
        return locallySourced;
    }

    @Override
    public String describe() {
        return "Ate " + super.describe() + (locallySourced ? " (local)" : "");
    }
}
