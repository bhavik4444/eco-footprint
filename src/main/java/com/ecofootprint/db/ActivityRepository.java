package com.ecofootprint.db;

import com.ecofootprint.model.Activity;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * [Unit II - Interfaces] The rest of the app talks to this interface, not to
 * the JDBC class directly. We could swap H2 for MySQL (or an in-memory list
 * for testing) by writing another class that implements it.
 */
public interface ActivityRepository {

    Activity save(Activity activity, String option);

    List<Activity> findByUserAndDate(String username, LocalDate date);

    List<Activity> findByUserBetween(String username, LocalDate from, LocalDate to);

    boolean updateQuantity(long id, String username, double quantity);

    boolean delete(long id, String username);

    double getDailyGoal(String username);

    void setDailyGoal(String username, double goal);

    /**
     * Adds the given daily essentials for one day, but only the first time that
     * day is seen for the user. Returns false if the day already had them
     * (so deleting an essential never brings it back).
     */
    boolean addEssentialsOnce(String username, LocalDate day, List<Activity> essentials);

    /** First day the user used the app; set to {@code day} if it isn't known yet. */
    LocalDate startDay(String username, LocalDate day);

    /** username -> average kg per active day over the last N days (for the leaderboard). */
    Map<String, Double> averageDailyByUser(int lastDays);
}
