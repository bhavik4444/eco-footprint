package com.ecofootprint.model;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * [Unit II - Preventing inheritance: final class]
 *
 * Holds the emission factor table. It is declared FINAL so nobody can subclass
 * it and quietly change the numbers, and its constructor is private so it can't
 * be instantiated - it is used only through static members.
 *
 * Values are approximate averages (kg CO2e per unit) taken from:
 *  - UK DEFRA/DESNZ GHG Conversion Factors 2024 (vehicles, flights, rail, bus)
 *  - India CEA CO2 Baseline Database (grid electricity, ~0.71 kg/kWh)
 *  - Poore & Nemecek (2018), Science (food)
 *  - IPCC 2006 guidelines (LPG combustion)
 *  - Published product life-cycle reports (clothes, electronics)
 *
 * [Unit IV - Collections] EnumMap + LinkedHashMap + unmodifiable views.
 */
public final class EmissionFactors {

    private EmissionFactors() {
        // no objects of this class
    }

    /** Multiplier for the extra warming caused by aircraft emissions at altitude. */
    public static final double RADIATIVE_FORCING = 1.9;

    private static final Map<Category, Map<String, EmissionFactor>> TABLE = new EnumMap<>(Category.class);

    // static block runs once, when the class is first loaded
    static {
        Map<String, EmissionFactor> travel = new LinkedHashMap<>();
        add(travel, "car_petrol", "Petrol car", "km", 0.170, 1500);
        add(travel, "car_diesel", "Diesel car", "km", 0.171, 1500);
        add(travel, "car_cng", "CNG car", "km", 0.120, 1500);
        add(travel, "car_ev", "Electric car (Indian grid)", "km", 0.105, 1500);
        add(travel, "motorbike", "Motorbike / scooter", "km", 0.113, 800);
        add(travel, "auto", "Auto-rickshaw", "km", 0.100, 300);
        add(travel, "cab", "Cab / taxi", "km", 0.180, 800);
        add(travel, "bus", "Bus", "km", 0.102, 1500);
        add(travel, "metro", "Metro", "km", 0.030, 300);
        add(travel, "train", "Train", "km", 0.035, 3000);
        add(travel, "flight_domestic", "Flight (domestic)", "km", 0.130, 4000);
        add(travel, "flight_international", "Flight (international)", "km", 0.100, 16000);
        add(travel, "cycle_walk", "Cycling / walking", "km", 0.0, 200);
        TABLE.put(Category.TRAVEL, travel);

        Map<String, EmissionFactor> food = new LinkedHashMap<>();
        add(food, "meal_vegan", "Vegan meal", "meals", 0.50, 10);
        add(food, "meal_veg", "Vegetarian meal (with dairy)", "meals", 0.90, 10);
        add(food, "meal_egg", "Egg-based meal", "meals", 1.20, 10);
        add(food, "meal_chicken", "Chicken meal", "meals", 1.80, 10);
        add(food, "meal_fish", "Fish meal", "meals", 1.70, 10);
        add(food, "meal_mutton", "Mutton meal", "meals", 7.00, 10);
        add(food, "meal_beef", "Beef meal", "meals", 9.50, 10);
        add(food, "milk", "Milk / tea / coffee with milk", "glasses", 0.60, 20);
        add(food, "food_delivery", "Food delivery order (packaging + bike)", "orders", 0.80, 10);
        TABLE.put(Category.FOOD, food);

        Map<String, EmissionFactor> energy = new LinkedHashMap<>();
        add(energy, "electricity", "Electricity", "kWh", 0.710, 200);
        add(energy, "ac", "Air conditioner (1.5 ton)", "hours", 1.065, 24);
        add(energy, "geyser", "Water heater / geyser", "hours", 1.420, 24);
        add(energy, "lpg", "LPG cooking gas", "kg", 2.980, 15);
        add(energy, "generator", "Diesel generator", "litres", 2.680, 50);
        TABLE.put(Category.ENERGY, energy);

        Map<String, EmissionFactor> shopping = new LinkedHashMap<>();
        add(shopping, "tshirt", "T-shirt", "items", 7.0, 20);
        add(shopping, "jeans", "Pair of jeans", "items", 33.0, 10);
        add(shopping, "shoes", "Pair of shoes", "items", 14.0, 10);
        add(shopping, "smartphone", "Smartphone", "items", 70.0, 3);
        add(shopping, "laptop", "Laptop", "items", 300.0, 3);
        add(shopping, "plastic_bag", "Plastic bag", "items", 0.033, 100);
        add(shopping, "plastic_bottle", "Plastic water bottle", "items", 0.083, 100);
        add(shopping, "online_parcel", "Online delivery parcel", "parcels", 0.500, 30);
        TABLE.put(Category.SHOPPING, shopping);
    }

    private static void add(Map<String, EmissionFactor> map, String key, String label,
                            String unit, double kgPerUnit, double maxPerDay) {
        map.put(key, new EmissionFactor(key, label, unit, kgPerUnit, maxPerDay));
    }

    /** Returns the factor or null if the key doesn't exist in that category. */
    public static EmissionFactor get(Category category, String key) {
        return TABLE.get(category).get(key);
    }

    /** Read-only view of one category, so callers can't modify the table. */
    public static Map<String, EmissionFactor> of(Category category) {
        return Collections.unmodifiableMap(TABLE.get(category));
    }
}
