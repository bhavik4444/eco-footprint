package com.ecofootprint.service;

import com.ecofootprint.model.Category;
import com.ecofootprint.model.Rating;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Immutable result object: totals, verdict, comparisons and tips. */
public class FootprintReport {

    private final double totalKg;
    private final double perDayKg;
    private final int days;
    private final double dailyGoal;
    private final Rating rating;
    private final Map<Category, Double> breakdown;
    private final List<Tip> tips;

    public FootprintReport(double totalKg, double perDayKg, int days, double dailyGoal,
                           Map<Category, Double> breakdown, List<Tip> tips) {
        this.totalKg = totalKg;
        this.perDayKg = perDayKg;
        this.days = days;
        this.dailyGoal = dailyGoal;
        this.rating = Rating.forDailyKg(perDayKg);
        this.breakdown = breakdown;
        this.tips = tips;
    }

    public double getTotalKg() { return totalKg; }
    public double getPerDayKg() { return perDayKg; }
    public Rating getRating() { return rating; }
    public Map<Category, Double> getBreakdown() { return breakdown; }
    public List<Tip> getTips() { return tips; }

    public boolean isWithinGoal() {
        return perDayKg <= dailyGoal;
    }

    /** Trees needed to absorb a full year of emissions at this daily rate. */
    public long treesToOffset() {
        return Math.round(perDayKg * 365 / Benchmarks.TREE_KG_PER_YEAR);
    }

    /** If every day were like this one, the yearly total in tonnes. */
    public double projectedTonnesPerYear() {
        return FootprintCalculator.round(perDayKg * 365 / 1000.0);
    }

    /** Converts to plain maps/lists so the JSON writer can serialise it. */
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalKg", totalKg);
        m.put("perDayKg", perDayKg);
        m.put("days", days);
        m.put("dailyGoal", dailyGoal);
        m.put("withinGoal", isWithinGoal());
        m.put("verdict", rating.isGood() ? "GOOD" : "BAD");
        m.put("rating", rating.name());
        m.put("ratingLabel", rating.getLabel());
        m.put("ratingColor", rating.getColor());
        m.put("ratingMessage", rating.getMessage());
        m.put("projectedTonnesPerYear", projectedTonnesPerYear());
        m.put("treesToOffset", treesToOffset());

        Map<String, Object> b = new LinkedHashMap<>();
        breakdown.forEach((cat, kg) -> b.put(cat.name(), kg));
        m.put("breakdown", b);

        Map<String, Object> compare = new LinkedHashMap<>();
        compare.put("you", perDayKg);
        compare.put("india", Benchmarks.INDIA_AVERAGE);
        compare.put("target", Benchmarks.SUSTAINABLE_TARGET);
        compare.put("world", Benchmarks.WORLD_AVERAGE);
        m.put("compare", compare);

        m.put("tips", tips.stream().map(Tip::toMap).toList());
        return m;
    }
}
