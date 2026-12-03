package com.ecofootprint.service;

import com.ecofootprint.model.Activity;
import com.ecofootprint.model.Category;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The core calculator.
 *
 * [Unit II - Polymorphism: method overloading] there are several methods all
 * called "calculate" with different parameter lists; the compiler picks one
 * based on the arguments (compile-time polymorphism).
 *
 * [Runtime polymorphism] a.calculateEmission() is called on the parent type
 * Activity, and Java runs the version from the actual subclass (Flight, Food...).
 *
 * [Unit IV - Collections] EnumMap, TreeMap, ArrayList, Collections.sort.
 */
public class FootprintCalculator {

    /** Total for a single activity. */
    public double calculate(Activity activity) {
        return activity.calculateEmission();   // dynamic dispatch picks the subclass version
    }

    /** Total for many activities. */
    public double calculate(Collection<? extends Activity> activities) {
        double total = 0;
        for (Activity a : activities) {        // enhanced for-loop uses the collection's Iterator
            total += a.calculateEmission();
        }
        return round(total);
    }

    /** Total for one category only (e.g. just TRAVEL). */
    public double calculate(Collection<? extends Activity> activities, Category category) {
        double total = 0;
        for (Activity a : activities) {
            if (a.getCategory() == category) {
                total += a.calculateEmission();
            }
        }
        return round(total);
    }

    /** Quick calculation directly from a quantity and a factor. */
    public double calculate(double quantity, double kgPerUnit) {
        return round(quantity * kgPerUnit);
    }

    /** Emission per category. EnumMap keeps categories in declaration order. */
    public Map<Category, Double> breakdown(Collection<? extends Activity> activities) {
        Map<Category, Double> map = new EnumMap<>(Category.class);
        for (Category c : Category.values()) {
            map.put(c, 0.0);
        }
        for (Activity a : activities) {
            map.merge(a.getCategory(), a.calculateEmission(), Double::sum);
        }
        map.replaceAll((k, v) -> round(v));
        return map;
    }

    /** Emission per day. TreeMap keeps the dates sorted automatically. */
    public TreeMap<LocalDate, Double> dailyTotals(Collection<? extends Activity> activities) {
        TreeMap<LocalDate, Double> days = new TreeMap<>();
        for (Activity a : activities) {
            days.merge(a.getDate(), a.calculateEmission(), Double::sum);
        }
        days.replaceAll((k, v) -> round(v));
        return days;
    }

    /** Biggest emitters first (uses Activity.compareTo). */
    public List<Activity> topEmitters(Collection<? extends Activity> activities, int limit) {
        List<Activity> sorted = new ArrayList<>(activities);
        Collections.sort(sorted);
        return sorted.subList(0, Math.min(limit, sorted.size()));
    }

    /** Builds the full result shown to the user. */
    public FootprintReport report(List<Activity> activities, int days, double dailyGoal) {
        double total = calculate(activities);
        double perDay = days > 0 ? round(total / days) : total;
        return new FootprintReport(total, perDay, days, dailyGoal, breakdown(activities),
                new TipsEngine().suggest(activities, perDay, dailyGoal));
    }

    static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
