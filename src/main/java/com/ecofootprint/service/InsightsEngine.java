package com.ecofootprint.service;

import com.ecofootprint.model.Activity;
import com.ecofootprint.model.Category;
import com.ecofootprint.model.EmissionFactor;
import com.ecofootprint.model.EmissionFactors;
import com.ecofootprint.model.Rating;
import com.ecofootprint.model.ShoppingActivity;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Usage analysis: looks at everything a user logged over the last couple of
 * weeks and explains it - which category dominates, whether things are getting
 * better, which habit costs the most - and builds a personal reduction plan
 * with the saving of each step per day and per year.
 *
 * Where TipsEngine looks at a single day, this class looks for PATTERNS across
 * days (an activity repeated on most days matters more than a one-off).
 *
 * [Unit IV - Collections] EnumMap, TreeMap, HashMap, ArrayList, Collections.sort,
 * plus records and Comparable for ranking.
 */
public class InsightsEngine {

    /**
     * How the 6.3 kg/day 1.5 degC budget could be shared between categories.
     * An illustrative split based on a typical Indian footprint (food is the
     * largest share, shopping the smallest).
     */
    private static final Map<Category, Double> BUDGET = new EnumMap<>(Category.class);

    static {
        BUDGET.put(Category.TRAVEL, 1.2);
        BUDGET.put(Category.FOOD, 3.4);
        BUDGET.put(Category.ENERGY, 1.1);
        BUDGET.put(Category.SHOPPING, 0.6);
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE d MMM");

    /** Everything logged for one subtype over the period (e.g. all petrol-car trips). */
    private static final class Habit {
        final String subtype;
        final Category category;
        final EmissionFactor factor;
        double quantity;
        double kg;
        final java.util.Set<LocalDate> days = new java.util.HashSet<>();
        boolean essential = true;   // true only if every entry was an automatic essential
        boolean secondHand = true;

        Habit(Activity a) {
            subtype = a.getSubtype();
            category = a.getCategory();
            factor = a.getFactor();
        }

        void add(Activity a) {
            quantity += a.getQuantity();
            kg += a.calculateEmission();
            days.add(a.getDate());
            essential &= a.isEssential();
            if (!(a instanceof ShoppingActivity s && s.isSecondHand())) {
                secondHand = false;
            }
        }
    }

    /** One step of the reduction plan. Sorted biggest saving first. */
    public record PlanStep(String id, String title, String detail, double perDay, int days, double total)
            implements Comparable<PlanStep> {

        @Override
        public int compareTo(PlanStep o) {
            return Double.compare(o.perDay, perDay);
        }

        Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("title", title);
            m.put("detail", detail);
            m.put("perDay", round(perDay));
            m.put("perYear", Math.round(perDay * 365));
            m.put("days", days);
            // flights and purchases are one-off events: show the saving once, not "per day"
            m.put("oneOff", id.startsWith("flight") || EmissionFactors.get(Category.SHOPPING, id) != null);
            m.put("total", round(total));             // saving over the whole period
            return m;
        }
    }

    private final FootprintCalculator calc = new FootprintCalculator();

    /**
     * @param activities everything in the period
     * @param end        last day of the period (inclusive)
     * @param periodDays length of the period
     * @param goal       the user's daily goal in kg
     */
    public Map<String, Object> analyse(List<Activity> activities, LocalDate end, int periodDays, double goal) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("periodDays", periodDays);
        out.put("goal", goal);
        out.put("bands", bands());

        TreeMap<LocalDate, Double> daily = calc.dailyTotals(activities);
        int logged = daily.size();
        out.put("loggedDays", logged);
        if (logged == 0) {
            out.put("findings", List.of());
            out.put("plan", List.of());
            return out;
        }

        double total = calc.calculate(activities);
        double avg = round(total / logged);
        Rating rating = Rating.forDailyKg(avg);
        out.put("avgPerDay", avg);
        out.put("ratingLabel", rating.getLabel());

        // ---- category shares against each category's slice of the budget
        Map<Category, Double> breakdown = calc.breakdown(activities);
        List<Map<String, Object>> cats = new ArrayList<>();
        Category biggest = Category.TRAVEL;
        for (Category c : Category.values()) {
            double perDay = breakdown.get(c) / logged;
            if (perDay > breakdown.get(biggest) / logged) {
                biggest = c;
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("category", c.name());
            m.put("label", c.getLabel());
            m.put("perDay", round(perDay));
            m.put("share", total > 0 ? Math.round(breakdown.get(c) / total * 100) : 0);
            m.put("budget", BUDGET.get(c));
            cats.add(m);
        }
        out.put("categories", cats);
        out.put("profile", profile(biggest, total > 0 ? breakdown.get(biggest) / total : 0));

        // ---- group by subtype to find habits
        Map<String, Habit> habits = new HashMap<>();
        for (Activity a : activities) {
            habits.computeIfAbsent(a.getSubtype(), k -> new Habit(a)).add(a);
        }

        List<String> findings = new ArrayList<>();
        addEssentialsShare(findings, activities, avg, logged);
        addTrend(findings, daily, end);
        addHabit(findings, habits, logged);
        addOverBudget(findings, breakdown, logged);
        addHeaviestDay(findings, daily, activities);
        addWeekendPattern(findings, daily);
        addGoalRecord(findings, daily, goal);
        out.put("findings", findings);

        // ---- the reduction plan
        List<PlanStep> plan = buildPlan(habits, logged);
        double allSavings = 0;
        for (PlanStep p : plan) {
            allSavings += p.perDay();
        }
        out.put("plan", plan.stream().map(PlanStep::toMap).toList());
        out.put("projectedIfAll", round(Math.max(0, avg - allSavings)));

        // a realistic next goal: 15% below the current average, never below the budget
        if (avg > goal * 1.05) {
            out.put("suggestedGoal", Math.max(goal, Math.round(avg * 0.85 * 10) / 10.0));
        }
        return out;
    }

    // ------------------------------------------------------------------ findings

    private void addEssentialsShare(List<String> f, List<Activity> list, double avg, int logged) {
        double essential = 0;
        for (Activity a : list) {
            if (a.isEssential()) {
                essential += a.calculateEmission();
            }
        }
        double perDay = essential / logged;
        if (perDay > 0.1 && avg > 0) {
            f.add(String.format("Daily essentials (meals, tea and home energy) are %s kg of your average day. "
                    + "The other %s kg comes from the travel, food and shopping you logged.",
                    kg(perDay), kg(Math.max(0, avg - perDay))));
        }
    }

    private void addTrend(List<String> f, TreeMap<LocalDate, Double> daily, LocalDate end) {
        LocalDate split = end.minusDays(6);
        double recent = 0, earlier = 0;
        int nRecent = 0, nEarlier = 0;
        for (Map.Entry<LocalDate, Double> e : daily.entrySet()) {
            if (e.getKey().isBefore(split)) {
                earlier += e.getValue();
                nEarlier++;
            } else {
                recent += e.getValue();
                nRecent++;
            }
        }
        if (nRecent == 0 || nEarlier == 0) {
            return;
        }
        double r = recent / nRecent, p = earlier / nEarlier;
        double change = (r - p) / p * 100;
        if (Math.abs(change) < 3) {
            f.add(String.format("Your average day this week (%s kg) is about the same as the week before.", kg(r)));
        } else if (r >= 2 * p) {
            f.add(String.format("Your average day this week is %s times as heavy as the week before: %s kg against %s kg.",
                    kg(r / p), kg(r), kg(p)));
        } else {
            f.add(String.format("Your average day this week is %d%% %s than the week before: %s kg against %s kg.",
                    Math.round(Math.abs(change)), change < 0 ? "lighter" : "heavier", kg(r), kg(p)));
        }
    }

    /** The repeated, non-essential activity that adds the most to an average day. */
    private void addHabit(List<String> f, Map<String, Habit> habits, int logged) {
        Habit top = null;
        for (Habit h : habits.values()) {
            if (!h.essential && h.days.size() >= 2 && h.kg > 0 && (top == null || h.kg > top.kg)) {
                top = h;
            }
        }
        if (top == null) {
            return;
        }
        double each = top.quantity / top.days.size();
        f.add(String.format("Your biggest habit is %s: on %d of %d days, about %s %s each day. "
                        + "It adds %s kg to your average day.",
                top.factor.label().toLowerCase(), top.days.size(), logged, num(each), unit(top.factor, each),
                kg(top.kg / logged)));
    }

    private void addOverBudget(List<String> f, Map<Category, Double> breakdown, int logged) {
        Category worst = null;
        double worstOver = 0;
        for (Category c : Category.values()) {
            double over = breakdown.get(c) / logged - BUDGET.get(c);
            if (over > worstOver) {
                worst = c;
                worstOver = over;
            }
        }
        if (worst != null && worstOver > 0.1) {
            f.add(String.format("%s is %s kg a day over its share of the 1.5 °C budget (%s kg).",
                    worst.getLabel(), kg(worstOver), kg(BUDGET.get(worst))));
        }
    }

    private void addHeaviestDay(List<String> f, TreeMap<LocalDate, Double> daily, List<Activity> list) {
        if (daily.size() < 2) {
            return;
        }
        LocalDate worst = Collections.max(daily.entrySet(), Map.Entry.comparingByValue()).getKey();
        Activity biggest = null;
        for (Activity a : list) {
            if (a.getDate().equals(worst) && (biggest == null || a.calculateEmission() > biggest.calculateEmission())) {
                biggest = a;
            }
        }
        if (biggest != null) {
            f.add(String.format("Your heaviest day was %s at %s kg, mostly from %s (%s kg).",
                    worst.format(DAY), kg(daily.get(worst)), biggest.getFactor().label().toLowerCase(),
                    kg(biggest.calculateEmission())));
        }
    }

    private void addWeekendPattern(List<String> f, TreeMap<LocalDate, Double> daily) {
        double we = 0, wd = 0;
        int nWe = 0, nWd = 0;
        for (Map.Entry<LocalDate, Double> e : daily.entrySet()) {
            DayOfWeek d = e.getKey().getDayOfWeek();
            if (d == DayOfWeek.SATURDAY || d == DayOfWeek.SUNDAY) {
                we += e.getValue();
                nWe++;
            } else {
                wd += e.getValue();
                nWd++;
            }
        }
        if (nWe == 0 || nWd == 0) {
            return;
        }
        double diff = we / nWe - wd / nWd;
        if (Math.abs(diff) >= 1) {
            f.add(String.format("Weekends run %s kg %s than weekdays.", kg(Math.abs(diff)), diff > 0 ? "heavier" : "lighter"));
        }
    }

    private void addGoalRecord(List<String> f, TreeMap<LocalDate, Double> daily, double goal) {
        if (daily.size() < 2) {
            return;
        }
        int within = 0;
        for (double v : daily.values()) {
            if (v <= goal) {
                within++;
            }
        }
        f.add(String.format("You stayed within your %s kg goal on %d of %d logged days.", kg(goal), within, daily.size()));
    }

    // ------------------------------------------------------------------ plan

    private List<PlanStep> buildPlan(Map<String, Habit> habits, int logged) {
        List<PlanStep> plan = new ArrayList<>();
        for (Habit h : habits.values()) {
            String when = h.days.size() == 1 ? "on the day you logged it"
                    : String.format("on the %d days you logged it", h.days.size());
            String[] swap = TipsEngine.swapFor(h.subtype);
            if (swap != null) {
                double better = 0;
                String alt = "a reusable one";
                if (swap[0] != null) {
                    EmissionFactor f = EmissionFactors.get(h.category, swap[0]);
                    better = h.quantity * f.kgPerUnit();
                    alt = f.label().toLowerCase();
                }
                plan.add(new PlanStep(h.subtype, swap[1],
                        String.format("Switch your %s %s of %s to %s (%s).", num(h.quantity),
                                unit(h.factor, h.quantity), h.factor.label().toLowerCase(), alt, when),
                        (h.kg - better) / logged, h.days.size(), h.kg - better));
                continue;
            }
            switch (h.subtype) {
                case "ac" -> plan.add(new PlanStep(h.subtype, "Set the AC to 24 °C and use a fan first",
                        "Each degree warmer saves about 6% of the AC's power; a fan uses a twentieth of it.",
                        h.kg * 0.25 / logged, h.days.size(), h.kg * 0.25));
                case "geyser" -> plan.add(new PlanStep(h.subtype, "Heat less water",
                        "Shorter hot showers or a solar heater cut the geyser's use by about a third.",
                        h.kg * 0.3 / logged, h.days.size(), h.kg * 0.3));
                case "electricity" -> plan.add(new PlanStep(h.subtype, "Cut standby power and switch to LED",
                        "Switching appliances off at the wall and using LED bulbs saves around 15% of home electricity.",
                        h.kg * 0.15 / logged, h.days.size(), h.kg * 0.15));
                case "flight_international" -> plan.add(new PlanStep(h.subtype, "Take one fewer long flight",
                        "A single long-haul trip can outweigh months of daily travel.", h.kg * 0.3 / logged, h.days.size(), h.kg * 0.3));
                case "lpg" -> plan.add(new PlanStep(h.subtype, "Cook with a lid and a pressure cooker",
                        "Covered pots and pressure cookers use about 20% less gas.", h.kg * 0.2 / logged, h.days.size(), h.kg * 0.2));
                default -> {
                    if (h.category == Category.SHOPPING && !h.secondHand && h.kg > 5) {
                        plan.add(new PlanStep(h.subtype, "Buy " + h.factor.label().toLowerCase() + " second-hand or repair",
                                "Most of a product's footprint comes from making it; pre-owned saves about 80%.",
                                h.kg * 0.8 / logged, h.days.size(), h.kg * 0.8));
                    }
                }
            }
        }
        plan.removeIf(p -> p.perDay() < 0.05);
        Collections.sort(plan);
        return plan.size() > 6 ? new ArrayList<>(plan.subList(0, 6)) : plan;
    }

    // ------------------------------------------------------------------ helpers

    private static Map<String, Object> profile(Category c, double share) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (share < 0.4) {
            m.put("key", "BALANCED");
            m.put("title", "Spread across everything");
            m.put("detail", "No single part of your life dominates, so small cuts everywhere add up.");
            return m;
        }
        String[] text = switch (c) {
            case TRAVEL -> new String[]{"Mostly travel", "Getting around is where your biggest cuts are."};
            case FOOD -> new String[]{"Mostly food", "What's on your plate matters most for you."};
            case ENERGY -> new String[]{"Mostly home energy", "Power and cooking gas at home are your main source."};
            case SHOPPING -> new String[]{"Mostly shopping", "Things you buy outweigh everything else you do."};
        };
        m.put("key", c.name());
        m.put("title", text[0]);
        m.put("detail", String.format("%d%% of your footprint. %s", Math.round(share * 100), text[1]));
        return m;
    }

    /** Rating thresholds, so the page can show the rating of a "what if" number. */
    private static List<Map<String, Object>> bands() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Rating r : Rating.values()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("upTo", Math.min(r.getUpperLimit(), 1e9));   // MAX_VALUE is not valid JSON-friendly
            m.put("label", r.getLabel());
            list.add(m);
        }
        return list;
    }

    private static String unit(EmissionFactor f, double qty) {
        return qty == 1 ? f.unit().replaceAll("s$", "") : f.unit();
    }

    private static String num(double v) {
        double r = Math.round(v * 10) / 10.0;
        return r == Math.floor(r) ? String.valueOf((long) r) : String.valueOf(r);
    }

    private static String kg(double v) {
        return String.format("%.1f", v);
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
