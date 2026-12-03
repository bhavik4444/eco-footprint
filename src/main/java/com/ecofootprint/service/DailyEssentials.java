package com.ecofootprint.service;

import com.ecofootprint.db.ActivityRepository;
import com.ecofootprint.exception.InvalidActivityException;
import com.ecofootprint.model.Activity;
import com.ecofootprint.model.ActivityFactory;
import com.ecofootprint.model.Category;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Daily essentials: the footprint of simply living through a day, which nobody
 * remembers to log - three meals, a couple of cups of tea and a share of the
 * home's electricity and cooking gas.
 *
 * They are added once per day per user, marked as "essential", and are normal
 * activities after that: the user can remove them like anything else, and a
 * removed essential is not added back.
 *
 * [Unit III - Multithreading: synchronization] several request threads can ask
 * for the same day at the same moment (the page loads the log, summary and
 * history in parallel). ensure() is synchronized so only one thread at a time
 * checks and adds; the database primary key is a second safety net.
 */
public class DailyEssentials {

    /** One essential item. A record is a compact immutable data class. */
    public record Item(Category category, String subtype, double quantity, String option) {
    }

    /**
     * Typical Indian household values. Energy is for a 4-person home and is
     * split by 4 (EnergyActivity divides by household size):
     *  - 3 vegetarian meals                       2.70 kg
     *  - 2 glasses of milk / tea with milk        1.20 kg
     *  - 4 kWh home electricity, 4 people         0.71 kg
     *  - 0.45 kg LPG cooking gas, 4 people        0.34 kg
     */
    public static final List<Item> ITEMS = List.of(
            new Item(Category.FOOD, "meal_veg", 3, "false"),
            new Item(Category.FOOD, "milk", 2, "false"),
            new Item(Category.ENERGY, "electricity", 4, "4"),
            new Item(Category.ENERGY, "lpg", 0.45, "4"));

    /** Never fill in more days than this in one go. */
    private static final int MAX_DAYS = 31;

    private final ActivityRepository repo;

    public DailyEssentials(ActivityRepository repo) {
        this.repo = repo;
    }

    /** Builds the essentials for one day as real Activity objects. */
    public List<Activity> forDay(String username, LocalDate day) throws InvalidActivityException {
        List<Activity> list = new ArrayList<>();
        for (Item item : ITEMS) {
            Activity a = ActivityFactory.create(item.category(), username, day,
                    item.subtype(), item.quantity(), item.option());
            a.setEssential(true);
            list.add(a);
        }
        return list;
    }

    /** Single day. */
    public void ensure(String username, LocalDate day) {
        ensure(username, day, day);
    }

    /**
     * Makes sure every day in [from, to] has had its essentials added, starting
     * no earlier than the first day the user opened the app and never in the future.
     */
    public synchronized void ensure(String username, LocalDate from, LocalDate to) {
        LocalDate start = repo.startDay(username, to);
        LocalDate first = from.isBefore(start) ? start : from;
        LocalDate last = to.isAfter(LocalDate.now().plusDays(1)) ? LocalDate.now().plusDays(1) : to;
        if (first.isBefore(last.minusDays(MAX_DAYS))) {
            first = last.minusDays(MAX_DAYS);
        }
        for (LocalDate d = first; !d.isAfter(last); d = d.plusDays(1)) {
            try {
                repo.addEssentialsOnce(username, d, forDay(username, d));
            } catch (InvalidActivityException e) {
                // the item list is fixed and valid; this would be a programming error
                throw new IllegalStateException("Daily essential is invalid: " + e.getMessage(), e);
            }
        }
    }

    /** Total kg of one day's essentials, shown on the page as a note. */
    public double dailyKg() {
        try {
            double total = 0;
            for (Activity a : forDay("system", LocalDate.now())) {
                total += a.calculateEmission();
            }
            return FootprintCalculator.round(total);
        } catch (InvalidActivityException e) {
            throw new IllegalStateException(e);
        }
    }
}
