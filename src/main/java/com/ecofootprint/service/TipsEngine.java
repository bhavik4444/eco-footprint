package com.ecofootprint.service;

import com.ecofootprint.model.Activity;
import com.ecofootprint.model.Category;
import com.ecofootprint.model.EmissionFactor;
import com.ecofootprint.model.EmissionFactors;
import com.ecofootprint.model.FlightActivity;
import com.ecofootprint.model.FoodActivity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * "Greener swap" recommender - the novel part of the project.
 *
 * Instead of generic advice, it looks at the user's OWN activities, finds a
 * lower-carbon alternative for each one (car -> metro, mutton -> chicken/veg,
 * AC -> fan, new -> second-hand...) and calculates exactly how many kg would be
 * saved. Tips are sorted so the biggest saving appears first.
 *
 * Uses: HashMap (swap table), HashSet (avoid duplicate tips), ArrayList + sort,
 * and the instanceof operator for type checks.
 */
public class TipsEngine {

    /** subtype -> [better alternative, reason] */
    private static final Map<String, String[]> SWAPS = new HashMap<>();

    static {
        SWAPS.put("car_petrol", new String[]{"metro", "Take the metro or bus"});
        SWAPS.put("car_diesel", new String[]{"metro", "Take the metro or bus"});
        SWAPS.put("car_cng", new String[]{"bus", "Take the bus"});
        SWAPS.put("cab", new String[]{"metro", "Take the metro instead of a cab"});
        SWAPS.put("motorbike", new String[]{"bus", "Use the bus for longer trips"});
        SWAPS.put("auto", new String[]{"cycle_walk", "Walk or cycle short distances"});
        SWAPS.put("flight_domestic", new String[]{"train", "Take the train for domestic trips"});
        SWAPS.put("meal_beef", new String[]{"meal_chicken", "Swap red meat for chicken"});
        SWAPS.put("meal_mutton", new String[]{"meal_chicken", "Swap mutton for chicken"});
        SWAPS.put("meal_chicken", new String[]{"meal_veg", "Try a vegetarian meal"});
        SWAPS.put("meal_fish", new String[]{"meal_veg", "Try a vegetarian meal"});
        SWAPS.put("meal_veg", new String[]{"meal_vegan", "Make some meals fully plant-based"});
        SWAPS.put("food_delivery", new String[]{"meal_veg", "Cook at home instead of ordering"});
        SWAPS.put("plastic_bottle", new String[]{null, "Carry a reusable bottle"});
        SWAPS.put("plastic_bag", new String[]{null, "Carry a cloth bag"});
    }

    /** The lower-carbon alternative for a subtype: [alternative key or null, advice], or null if none. */
    static String[] swapFor(String subtype) {
        return SWAPS.get(subtype);
    }

    public List<Tip> suggest(List<Activity> activities, double perDayKg, double dailyGoal) {
        List<Tip> tips = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        for (Activity a : activities) {
            String[] swap = SWAPS.get(a.getSubtype());
            if (swap != null && seen.add(a.getSubtype())) {
                double current = a.calculateEmission();
                double better = 0;
                String alternative = "the reusable option";
                if (swap[0] != null) {
                    EmissionFactor alt = EmissionFactors.get(a.getCategory(), swap[0]);
                    better = a.getQuantity() * alt.kgPerUnit();
                    alternative = alt.label();
                }
                double saving = current - better;
                if (saving > 0.05) {
                    tips.add(new Tip(swap[1], String.format(
                            "For your %s %s of %s, choosing %s would cut %.2f kg CO2e down to %.2f kg.",
                            fmt(a.getQuantity()), a.getQuantity() == 1 ? a.getFactor().unit().replaceAll("s$", "") : a.getFactor().unit(), a.getFactor().label().toLowerCase(),
                            alternative.toLowerCase(), current, better), saving));
                }
            }

            // [instanceof] category-specific advice that needs the subclass type
            if (a instanceof FlightActivity && seen.add("flight-note")) {
                tips.add(new Tip("Flights are the biggest single item",
                        "One flight can outweigh weeks of daily travel. Combine trips or choose trains where possible.",
                        a.calculateEmission() * 0.3));
            }
            if (a instanceof FoodActivity food && !food.isLocallySourced()
                    && food.calculateEmission() > 1.0 && seen.add("local-food")) {
                tips.add(new Tip("Buy local and seasonal",
                        "Local produce cuts transport emissions by about 10%.", food.calculateEmission() * 0.1));
            }
            if ("ac".equals(a.getSubtype()) && seen.add("ac-temp")) {
                tips.add(new Tip("Set the AC to 24 degC or use a fan",
                        "Every degree higher saves about 6% energy. A fan uses ~95% less power than an AC.",
                        a.calculateEmission() * 0.25));
            }
            if (a.getCategory() == Category.SHOPPING && a.calculateEmission() > 5 && seen.add("second-hand")) {
                tips.add(new Tip("Consider second-hand or repairing",
                        "Most of a product's footprint comes from manufacturing. Pre-owned items save ~80%.",
                        a.calculateEmission() * 0.8));
            }
        }

        Collections.sort(tips);   // biggest saving first (Tip implements Comparable)

        if (tips.isEmpty()) {
            tips.add(perDayKg <= dailyGoal
                    ? new Tip("Great job!", "Your footprint is within your daily goal. Keep logging to track trends.", 0)
                    : new Tip("Log more details", "Add your travel, meals and energy use to get personalised tips.", 0));
        }
        return tips.size() > 5 ? new ArrayList<>(tips.subList(0, 5)) : tips;
    }

    private static String fmt(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v) : String.valueOf(v);
    }
}
