package com.ecofootprint.model;

import com.ecofootprint.exception.InvalidActivityException;

import java.time.LocalDate;

/**
 * [Unit II - Abstract classes & methods, Inheritance]
 *
 * The parent of every activity (travel, food, energy, shopping).
 * - It is ABSTRACT: you can't do "new Activity(...)", only create a subclass.
 * - It holds what all activities share (user, date, type, quantity) and the
 *   validation logic, so the subclasses don't repeat it.
 * - getCategory() is an ABSTRACT METHOD: each subclass must provide it.
 * - calculateEmission() has a default body that subclasses may OVERRIDE
 *   (FoodActivity, FlightActivity and ShoppingActivity do).
 *
 * Abstract class vs interface: Activity has state (fields) and a constructor,
 * which an interface can't have. Calculable/Describable only declare behaviour.
 */
public abstract class Activity implements Calculable, Describable, Comparable<Activity> {

    private long id;                        // private: only reachable through getters (encapsulation)
    private boolean essential;              // true for the daily essentials added automatically
    private final String username;
    private final LocalDate date;
    protected final String subtype;         // protected: visible to subclasses
    protected final double quantity;
    protected final EmissionFactor factor;

    protected Activity(String username, LocalDate date, String subtype, double quantity)
            throws InvalidActivityException {
        if (username == null || username.isBlank()) {
            throw new InvalidActivityException("Please enter a user name", "username");
        }
        this.factor = EmissionFactors.get(getCategory(), subtype);
        if (factor == null) {
            throw new InvalidActivityException("Unknown " + getCategory().getLabel()
                    + " activity: " + subtype, "subtype");
        }
        if (Double.isNaN(quantity) || quantity <= 0) {
            throw new InvalidActivityException("Quantity must be greater than zero", "quantity");
        }
        if (quantity > factor.maxPerDay()) {
            throw new InvalidActivityException(String.format(
                    "%.0f %s of %s in one day looks wrong (max %.0f)",
                    quantity, factor.unit(), factor.label(), factor.maxPerDay()), "quantity");
        }
        if (date != null && date.isAfter(LocalDate.now().plusDays(1))) {
            throw new InvalidActivityException("You can't log activities in the future", "date");
        }
        this.username = username.trim().toLowerCase();
        this.date = (date == null) ? LocalDate.now() : date;
        this.subtype = subtype;
        this.quantity = quantity;
    }

    /** Every subclass must say which category it belongs to. */
    public abstract Category getCategory();

    /** Base formula: quantity x emission factor. Subclasses can override this. */
    @Override
    public double calculateEmission() {
        return round(quantity * factor.kgPerUnit());
    }

    /** [Polymorphism] Overridden in subclasses to add category-specific wording. */
    @Override
    public String describe() {
        String unit = quantity == 1 ? factor.unit().replaceAll("s$", "") : factor.unit();
        return String.format("%s - %s %s", factor.label(), trim(quantity), unit);
    }

    /**
     * [Preventing overriding: final method]
     * The id is assigned by the database. Making the getter final means no
     * subclass can change how an activity is identified.
     */
    public final long getId() {
        return id;
    }

    public final void setId(long id) {
        this.id = id;
    }

    /** Daily essentials (meals, tea, home energy) are added for the user each day and can be removed. */
    public boolean isEssential() { return essential; }
    public void setEssential(boolean essential) { this.essential = essential; }

    public String getUsername() { return username; }
    public LocalDate getDate() { return date; }
    public String getSubtype() { return subtype; }
    public double getQuantity() { return quantity; }
    public EmissionFactor getFactor() { return factor; }

    /** Sort activities from highest emission to lowest (used by Collections.sort). */
    @Override
    public int compareTo(Activity other) {
        return Double.compare(other.calculateEmission(), this.calculateEmission());
    }

    @Override
    public String toString() {
        return describe() + " = " + formattedEmission();
    }

    protected static double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }

    protected static String trim(double v) {
        return (v == Math.floor(v)) ? String.valueOf((long) v) : String.valueOf(v);
    }
}
