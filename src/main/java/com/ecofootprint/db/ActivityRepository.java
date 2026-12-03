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

    /** username -> average kg per active day over the last N days (for the leaderboard). */
    Map<String, Double> averageDailyByUser(int lastDays);
}
