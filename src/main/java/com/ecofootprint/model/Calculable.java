package com.ecofootprint.model;

/**
 * [Unit II - Interfaces: defining an interface]
 *
 * Anything that can produce a carbon emission figure. An interface only says
 * WHAT must be done (calculateEmission), not HOW. Activity implements it, and
 * every subclass ends up with its own "how".
 */
public interface Calculable {

    /** Unit used for every emission value in the project. */
    String UNIT = "kg CO2e";   // interface fields are public static final automatically

    /** @return emission in kilograms of CO2-equivalent */
    double calculateEmission();

    /** Default method (Java 8+): a ready-made implementation every class gets for free. */
    default String formattedEmission() {
        return String.format("%.2f %s", calculateEmission(), UNIT);
    }
}
