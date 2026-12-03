package com.ecofootprint.web;

import com.ecofootprint.db.ActivityRepository;
import com.ecofootprint.model.Activity;
import com.ecofootprint.model.ActivityFactory;
import com.ecofootprint.model.Category;
import com.ecofootprint.model.EmissionFactor;
import com.ecofootprint.model.EmissionFactors;
import com.ecofootprint.model.EnergyActivity;
import com.ecofootprint.model.FoodActivity;
import com.ecofootprint.model.ShoppingActivity;
import com.ecofootprint.service.DailyEssentials;
import com.ecofootprint.service.FootprintCalculator;
import com.ecofootprint.service.FootprintReport;
import com.ecofootprint.service.InsightsEngine;
import com.ecofootprint.threads.CommunityStatsWorker;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * All REST endpoints. Each one is a small static nested class that EXTENDS
 * ApiHandler and OVERRIDES only the HTTP methods it supports.
 */
public final class Handlers {

    private Handlers() {
    }

    /** Converts an Activity to a Map for JSON. Uses instanceof to add subclass-only fields. */
    static Map<String, Object> toMap(Activity a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", a.getId());
        m.put("category", a.getCategory().name());
        m.put("subtype", a.getSubtype());
        m.put("label", a.getFactor().label());
        m.put("quantity", a.getQuantity());
        m.put("unit", a.getFactor().unit());
        m.put("emission", a.calculateEmission());
        m.put("date", a.getDate().toString());
        m.put("description", a.describe());
        m.put("type", a.getClass().getSimpleName());   // shows which subclass was created
        m.put("essential", a.isEssential());
        if (a instanceof FoodActivity f && f.isLocallySourced()) m.put("note", "local");
        if (a instanceof ShoppingActivity s && s.isSecondHand()) m.put("note", "second-hand");
        if (a instanceof EnergyActivity e && e.getHouseholdSize() > 1) m.put("note", "shared by " + e.getHouseholdSize());
        return m;
    }

    static List<Map<String, Object>> toMaps(List<Activity> list) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Activity a : list) {
            out.add(toMap(a));
        }
        return out;
    }

    // ------------------------------------------------------------------ GET /api/factors
    public static class FactorsHandler extends ApiHandler {
        @Override
        protected Object get(Request req) {
            Map<String, Object> out = new LinkedHashMap<>();
            for (Category c : Category.values()) {
                List<Map<String, Object>> items = new ArrayList<>();
                for (EmissionFactor f : EmissionFactors.of(c).values()) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("key", f.key());
                    m.put("label", f.label());
                    m.put("unit", f.unit());
                    m.put("factor", f.kgPerUnit());
                    items.add(m);
                }
                Map<String, Object> cat = new LinkedHashMap<>();
                cat.put("label", c.getLabel());
                cat.put("items", items);
                out.put(c.name(), cat);
            }
            return out;
        }
    }

    // ------------------------------------------------------------------ /api/activities
    public static class ActivitiesHandler extends ApiHandler {
        private final ActivityRepository repo;
        private final CommunityStatsWorker stats;
        private final DailyEssentials essentials;

        public ActivitiesHandler(ActivityRepository repo, CommunityStatsWorker stats, DailyEssentials essentials) {
            this.repo = repo;
            this.stats = stats;
            this.essentials = essentials;
        }

        @Override
        protected Object get(Request req) {
            String user = req.require("user");
            LocalDate date = req.dateParam("date");
            essentials.ensure(user, date);            // first visit of the day adds meals, tea, home energy
            return toMaps(repo.findByUserAndDate(user, date));
        }

        @Override
        protected Object post(Request req) throws Exception {
            String option = req.bodyString("option");
            Activity a = ActivityFactory.create(
                    Category.fromString(req.require("category")),
                    req.require("user"),
                    req.dateParam("date"),
                    req.require("subtype"),
                    req.bodyDouble("quantity"),
                    option);                          // may throw InvalidActivityException
            repo.save(a, option);
            // refresh leaderboard on a separate short-lived thread so the user doesn't wait
            new Thread(stats::refresh, "stats-refresh").start();
            return toMap(a);
        }

        @Override
        protected Object put(Request req) {
            long id = Long.parseLong(req.require("id"));
            boolean ok = repo.updateQuantity(id, req.require("user"), req.bodyDouble("quantity"));
            return Map.of("updated", ok);
        }

        @Override
        protected Object delete(Request req) {
            long id = Long.parseLong(req.require("id"));
            return Map.of("deleted", repo.delete(id, req.require("user")));
        }
    }

    // ------------------------------------------------------------------ GET /api/summary
    public static class SummaryHandler extends ApiHandler {
        private final ActivityRepository repo;
        private final DailyEssentials essentials;
        private final FootprintCalculator calc = new FootprintCalculator();

        public SummaryHandler(ActivityRepository repo, DailyEssentials essentials) {
            this.repo = repo;
            this.essentials = essentials;
        }

        @Override
        protected Object get(Request req) {
            String user = req.require("user");
            LocalDate date = req.dateParam("date");
            int days = req.param("days") == null ? 1 : Integer.parseInt(req.param("days"));
            if (days < 1 || days > 365) {
                throw new IllegalArgumentException("days must be between 1 and 365");
            }
            essentials.ensure(user, date.minusDays(days - 1L), date);
            List<Activity> list = repo.findByUserBetween(user, date.minusDays(days - 1L), date);

            // average over the days that actually have data (HashSet removes duplicates)
            Set<LocalDate> activeDays = new HashSet<>();
            for (Activity a : list) {
                activeDays.add(a.getDate());
            }
            FootprintReport report = calc.report(list, Math.max(1, activeDays.size()), repo.getDailyGoal(user));

            Map<String, Object> out = report.toMap();
            out.put("activityCount", list.size());
            out.put("top", toMaps(calc.topEmitters(list, 3)));
            out.put("essentialsKg", essentials.dailyKg());
            return out;
        }
    }

    // ------------------------------------------------------------------ GET /api/history
    public static class HistoryHandler extends ApiHandler {
        private final ActivityRepository repo;
        private final DailyEssentials essentials;
        private final FootprintCalculator calc = new FootprintCalculator();

        public HistoryHandler(ActivityRepository repo, DailyEssentials essentials) {
            this.repo = repo;
            this.essentials = essentials;
        }

        @Override
        protected Object get(Request req) {
            String user = req.require("user");
            int days = req.param("days") == null ? 7 : Math.min(60, Integer.parseInt(req.param("days")));
            LocalDate end = req.dateParam("date");
            LocalDate start = end.minusDays(days - 1L);
            essentials.ensure(user, start, end);

            TreeMap<LocalDate, Double> totals = calc.dailyTotals(repo.findByUserBetween(user, start, end));
            List<Map<String, Object>> series = new ArrayList<>();
            for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("date", d.toString());
                row.put("kg", totals.getOrDefault(d, 0.0));
                series.add(row);
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("goal", repo.getDailyGoal(user));
            out.put("series", series);
            return out;
        }
    }

    // ------------------------------------------------------------------ GET /api/insights
    /** Analysis of the last 14 days: patterns, budget shares and a personal reduction plan. */
    public static class InsightsHandler extends ApiHandler {
        private static final int PERIOD = 14;
        private final ActivityRepository repo;
        private final DailyEssentials essentials;
        private final InsightsEngine engine = new InsightsEngine();

        public InsightsHandler(ActivityRepository repo, DailyEssentials essentials) {
            this.repo = repo;
            this.essentials = essentials;
        }

        @Override
        protected Object get(Request req) {
            String user = req.require("user");
            LocalDate end = req.dateParam("date");
            LocalDate start = end.minusDays(PERIOD - 1L);
            essentials.ensure(user, start, end);
            return engine.analyse(repo.findByUserBetween(user, start, end), end, PERIOD, repo.getDailyGoal(user));
        }
    }

    // ------------------------------------------------------------------ /api/goal
    public static class GoalHandler extends ApiHandler {
        private final ActivityRepository repo;

        public GoalHandler(ActivityRepository repo) {
            this.repo = repo;
        }

        @Override
        protected Object get(Request req) {
            return Map.of("goal", repo.getDailyGoal(req.require("user")));
        }

        @Override
        protected Object put(Request req) {
            double goal = req.bodyDouble("goal");
            if (goal < 1 || goal > 100) {
                throw new IllegalArgumentException("Goal must be between 1 and 100 kg per day");
            }
            repo.setDailyGoal(req.require("user"), goal);
            return Map.of("goal", goal);
        }
    }

    // ------------------------------------------------------------------ POST /api/estimate
    /** Calculates a list of activities WITHOUT saving them (quick check for guests). */
    public static class EstimateHandler extends ApiHandler {
        private final FootprintCalculator calc = new FootprintCalculator();

        @Override
        @SuppressWarnings("unchecked")
        protected Object post(Request req) throws Exception {
            Object items = req.body().get("items");
            if (!(items instanceof List<?> rows) || rows.isEmpty()) {
                throw new IllegalArgumentException("Add at least one activity");
            }
            List<Activity> list = new ArrayList<>();
            for (Object o : rows) {
                Map<String, Object> r = (Map<String, Object>) o;
                Object q = r.get("quantity");
                list.add(ActivityFactory.create(Category.fromString(String.valueOf(r.get("category"))),
                        "guest", LocalDate.now(), String.valueOf(r.get("subtype")),
                        q instanceof Number n ? n.doubleValue() : Double.parseDouble(String.valueOf(q)),
                        r.get("option") == null ? null : String.valueOf(r.get("option"))));
            }
            Map<String, Object> out = calc.report(list, 1, 6.3).toMap();
            out.put("items", toMaps(list));
            return out;
        }
    }

    // ------------------------------------------------------------------ GET /api/community
    public static class CommunityHandler extends ApiHandler {
        private final CommunityStatsWorker stats;

        public CommunityHandler(CommunityStatsWorker stats) {
            this.stats = stats;
        }

        @Override
        protected Object get(Request req) {
            return stats.getSnapshot();
        }
    }

    // ------------------------------------------------------------------ GET /api/health
    public static class HealthHandler extends ApiHandler {
        @Override
        protected Object get(Request req) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("status", "ok");
            m.put("java", System.getProperty("java.version"));
            m.put("activeThreads", Thread.activeCount());
            return m;
        }
    }
}
