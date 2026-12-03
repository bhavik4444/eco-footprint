package com.ecofootprint.model;

import com.ecofootprint.exception.InvalidActivityException;

import java.time.LocalDate;

/**
 * Factory: turns plain values (from the web form, the database or the Swing
 * window) into the right Activity subclass. The rest of the program only works
 * with the parent type "Activity" - that's runtime polymorphism.
 */
public final class ActivityFactory {

    private ActivityFactory() {
    }

    public static Activity create(Category category, String username, LocalDate date,
                                  String subtype, double quantity, String option)
            throws InvalidActivityException {
        if (category == null) {
            throw new InvalidActivityException("Category is required", "category");
        }
        if (subtype == null || subtype.isBlank()) {
            throw new InvalidActivityException("Please choose an activity", "subtype");
        }
        // "option" carries the extra flag for each category (local food, second-hand, household size)
        switch (category) {
            case TRAVEL:
                return subtype.startsWith("flight")
                        ? new FlightActivity(username, date, subtype, quantity)
                        : new TravelActivity(username, date, subtype, quantity);
            case FOOD:
                return new FoodActivity(username, date, subtype, quantity, isTrue(option));
            case ENERGY:
                return new EnergyActivity(username, date, subtype, quantity, parseHousehold(option));
            case SHOPPING:
                return new ShoppingActivity(username, date, subtype, quantity, isTrue(option));
            default:
                throw new InvalidActivityException("Unsupported category " + category);
        }
    }

    /** [Method overloading] same name, fewer parameters. */
    public static Activity create(Category category, String username, LocalDate date,
                                  String subtype, double quantity) throws InvalidActivityException {
        return create(category, username, date, subtype, quantity, null);
    }

    private static boolean isTrue(String option) {
        return "true".equalsIgnoreCase(option) || "1".equals(option);
    }

    private static int parseHousehold(String option) throws InvalidActivityException {
        if (option == null || option.isBlank() || "false".equals(option)) {
            return 1;
        }
        try {
            return (int) Double.parseDouble(option);
        } catch (NumberFormatException e) {
            // turn an unchecked exception into our own meaningful checked one
            throw new InvalidActivityException("Household size must be a number", "household");
        }
    }
}
