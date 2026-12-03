package com.ecofootprint.model;

/** The four kinds of daily activity a user can log. */
public enum Category {
    TRAVEL("Travel"),
    FOOD("Food"),
    ENERGY("Home Energy"),
    SHOPPING("Shopping");

    private final String label;

    Category(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** [Overriding Object.toString] Swing's JComboBox shows this text. */
    @Override
    public String toString() {
        return label;
    }

    /** Case-insensitive lookup that gives a friendly error instead of a crash. */
    public static Category fromString(String value) {
        for (Category c : values()) {
            if (c.name().equalsIgnoreCase(value)) {
                return c;
            }
        }
        throw new IllegalArgumentException("Unknown category: " + value);
    }
}
