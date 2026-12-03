package com.ecofootprint.db;

import com.ecofootprint.exception.DataAccessException;
import com.ecofootprint.exception.InvalidActivityException;
import com.ecofootprint.model.Activity;
import com.ecofootprint.model.ActivityFactory;
import com.ecofootprint.model.Category;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * [Unit IV - JDBC: querying, processing results, updating data]
 *
 * Uses PreparedStatement everywhere: values are sent separately from the SQL
 * text with "?" placeholders, which prevents SQL injection.
 */
public class JdbcActivityRepository implements ActivityRepository {

    private final DatabaseManager db;

    public JdbcActivityRepository(DatabaseManager db) {
        this.db = db;
    }

    @Override
    public Activity save(Activity a, String option) {
        ensureUser(a.getUsername());
        try (Connection con = db.getConnection()) {
            return insert(con, a, option);
        } catch (SQLException e) {
            throw new DataAccessException("Could not save activity", e);
        }
    }

    /** One INSERT, shared by save() and addEssentialsOnce() so both use the same SQL. */
    private Activity insert(Connection con, Activity a, String option) throws SQLException {
        String sql = "INSERT INTO activities (username, category, subtype, quantity, option_value, emission, activity_date, is_essential) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, a.getUsername());
            ps.setString(2, a.getCategory().name());
            ps.setString(3, a.getSubtype());
            ps.setDouble(4, a.getQuantity());
            ps.setString(5, option);
            ps.setDouble(6, a.calculateEmission());
            ps.setDate(7, Date.valueOf(a.getDate()));
            ps.setBoolean(8, a.isEssential());
            ps.executeUpdate();                                // INSERT -> executeUpdate
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    a.setId(keys.getLong(1));
                }
            }
            return a;
        }
    }

    @Override
    public boolean addEssentialsOnce(String username, LocalDate day, List<Activity> essentials) {
        ensureUser(username);
        String mark = "INSERT INTO essential_days (username, log_date) VALUES (?, ?)";
        try (Connection con = db.getConnection()) {
            con.setAutoCommit(false);                          // transaction: the marker and the rows together
            try (PreparedStatement ps = con.prepareStatement(mark)) {
                ps.setString(1, normalise(username));
                ps.setDate(2, Date.valueOf(day));
                ps.executeUpdate();                            // fails with a duplicate key if already done
                for (Activity a : essentials) {
                    insert(con, a, optionOf(a));
                }
                con.commit();
                return true;
            } catch (SQLException e) {
                con.rollback();
                if ("23505".equals(e.getSQLState())) {         // 23505 = unique/primary key violation
                    return false;
                }
                throw e;
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not add daily essentials", e);
        }
    }

    @Override
    public LocalDate startDay(String username, LocalDate day) {
        ensureUser(username);
        String set = "UPDATE users SET start_day = ? WHERE username = ? AND start_day IS NULL";
        String get = "SELECT start_day FROM users WHERE username = ?";
        try (Connection con = db.getConnection();
             PreparedStatement up = con.prepareStatement(set);
             PreparedStatement ps = con.prepareStatement(get)) {
            up.setDate(1, Date.valueOf(day));
            up.setString(2, normalise(username));
            up.executeUpdate();
            ps.setString(1, normalise(username));
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getDate(1) != null ? rs.getDate(1).toLocalDate() : day;
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not read start day", e);
        }
    }

    /** The option string each subclass was created with, so it can be stored again. */
    private static String optionOf(Activity a) {
        if (a instanceof com.ecofootprint.model.EnergyActivity e) return String.valueOf(e.getHouseholdSize());
        if (a instanceof com.ecofootprint.model.FoodActivity f) return String.valueOf(f.isLocallySourced());
        if (a instanceof com.ecofootprint.model.ShoppingActivity s) return String.valueOf(s.isSecondHand());
        return null;
    }

    @Override
    public List<Activity> findByUserAndDate(String username, LocalDate date) {
        return findByUserBetween(username, date, date);
    }

    @Override
    public List<Activity> findByUserBetween(String username, LocalDate from, LocalDate to) {
        String sql = "SELECT * FROM activities WHERE username = ? AND activity_date BETWEEN ? AND ? "
                + "ORDER BY activity_date, id";
        List<Activity> list = new ArrayList<>();
        try (Connection con = db.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, normalise(username));
            ps.setDate(2, Date.valueOf(from));
            ps.setDate(3, Date.valueOf(to));
            try (ResultSet rs = ps.executeQuery()) {          // SELECT -> executeQuery
                while (rs.next()) {                           // walk through each row
                    Activity a = mapRow(rs);
                    if (a != null) {
                        list.add(a);
                    }
                }
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not load activities", e);
        }
        return list;
    }

    @Override
    public boolean updateQuantity(long id, String username, double quantity) {
        // Re-create the activity with the new quantity so validation + emission are recalculated
        String select = "SELECT * FROM activities WHERE id = ? AND username = ?";
        String update = "UPDATE activities SET quantity = ?, emission = ? WHERE id = ? AND username = ?";
        try (Connection con = db.getConnection()) {
            con.setAutoCommit(false);                          // transaction: both steps or nothing
            try (PreparedStatement ps = con.prepareStatement(select)) {
                ps.setLong(1, id);
                ps.setString(2, normalise(username));
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return false;
                    }
                    Activity updated = ActivityFactory.create(Category.valueOf(rs.getString("category")),
                            rs.getString("username"), rs.getDate("activity_date").toLocalDate(),
                            rs.getString("subtype"), quantity, rs.getString("option_value"));
                    try (PreparedStatement up = con.prepareStatement(update)) {
                        up.setDouble(1, quantity);
                        up.setDouble(2, updated.calculateEmission());
                        up.setLong(3, id);
                        up.setString(4, normalise(username));
                        int rows = up.executeUpdate();
                        con.commit();
                        return rows == 1;
                    }
                }
            } catch (InvalidActivityException e) {
                con.rollback();
                throw new IllegalArgumentException(e.getMessage(), e);
            } catch (SQLException e) {
                con.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not update activity", e);
        }
    }

    @Override
    public boolean delete(long id, String username) {
        String sql = "DELETE FROM activities WHERE id = ? AND username = ?";
        try (Connection con = db.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setLong(1, id);
            ps.setString(2, normalise(username));
            return ps.executeUpdate() == 1;                   // number of rows deleted
        } catch (SQLException e) {
            throw new DataAccessException("Could not delete activity", e);
        }
    }

    @Override
    public double getDailyGoal(String username) {
        String sql = "SELECT daily_goal FROM users WHERE username = ?";
        try (Connection con = db.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, normalise(username));
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getDouble(1) : 6.3;
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not read goal", e);
        }
    }

    @Override
    public void setDailyGoal(String username, double goal) {
        ensureUser(username);
        String sql = "UPDATE users SET daily_goal = ? WHERE username = ?";
        try (Connection con = db.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setDouble(1, goal);
            ps.setString(2, normalise(username));
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException("Could not update goal", e);
        }
    }

    @Override
    public Map<String, Double> averageDailyByUser(int lastDays) {
        // GROUP BY in a sub-query: first total per user per day, then average per user
        String sql = """
                SELECT username, AVG(day_total) AS avg_daily FROM (
                    SELECT username, activity_date, SUM(emission) AS day_total
                    FROM activities WHERE activity_date >= ?
                    GROUP BY username, activity_date
                ) t GROUP BY username ORDER BY avg_daily ASC""";
        Map<String, Double> result = new LinkedHashMap<>();
        try (Connection con = db.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setDate(1, Date.valueOf(LocalDate.now().minusDays(lastDays)));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.put(rs.getString("username"), rs.getDouble("avg_daily"));
                }
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not compute community stats", e);
        }
        return result;
    }

    // MERGE = insert the user if they don't exist yet
    private void ensureUser(String username) {
        String sql = "MERGE INTO users (username) KEY (username) VALUES (?)";
        try (Connection con = db.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, normalise(username));
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException("Could not create user", e);
        }
    }

    /** Turns one database row back into the correct Activity subclass. */
    private Activity mapRow(ResultSet rs) throws SQLException {
        try {
            Activity a = ActivityFactory.create(
                    Category.valueOf(rs.getString("category")),
                    rs.getString("username"),
                    rs.getDate("activity_date").toLocalDate(),
                    rs.getString("subtype"),
                    rs.getDouble("quantity"),
                    rs.getString("option_value"));
            a.setId(rs.getLong("id"));
            a.setEssential(rs.getBoolean("is_essential"));
            return a;
        } catch (InvalidActivityException e) {
            // an old row no longer passes validation (e.g. factor removed) - skip it but keep running
            System.err.println("Skipping invalid row " + rs.getLong("id") + ": " + e.getMessage());
            return null;
        }
    }

    private static String normalise(String username) {
        return username == null ? "" : username.trim().toLowerCase();
    }
}
