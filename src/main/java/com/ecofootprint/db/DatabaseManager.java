package com.ecofootprint.db;

import com.ecofootprint.exception.DataAccessException;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * [Unit IV - JDBC: connecting to a database]
 *
 * Opens connections to an H2 database (a SQL database written in Java that
 * stores its data in a file under ./data). Steps of JDBC:
 *   1. load the driver   2. get a Connection   3. create a Statement
 *   4. execute SQL       5. process the ResultSet   6. close everything
 */
public class DatabaseManager {

    private final String url;
    private final String user = "sa";
    private final String password = "";

    public DatabaseManager(String dbPath) {
        this.url = "jdbc:h2:" + dbPath + ";MODE=MySQL;DB_CLOSE_DELAY=-1";
        try {
            Class.forName("org.h2.Driver");          // step 1: load the JDBC driver class
        } catch (ClassNotFoundException e) {
            throw new DataAccessException("H2 JDBC driver not found on classpath", e);
        }
        createTables();
    }

    /** Step 2: every caller gets its own Connection and closes it with try-with-resources. */
    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    private void createTables() {
        String users = """
                CREATE TABLE IF NOT EXISTS users (
                    username   VARCHAR(40) PRIMARY KEY,
                    daily_goal DOUBLE      NOT NULL DEFAULT 6.3,
                    created_at TIMESTAMP   DEFAULT CURRENT_TIMESTAMP
                )""";
        String activities = """
                CREATE TABLE IF NOT EXISTS activities (
                    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
                    username      VARCHAR(40) NOT NULL,
                    category      VARCHAR(20) NOT NULL,
                    subtype       VARCHAR(40) NOT NULL,
                    quantity      DOUBLE      NOT NULL,
                    option_value  VARCHAR(20),
                    emission      DOUBLE      NOT NULL,
                    activity_date DATE        NOT NULL,
                    created_at    TIMESTAMP   DEFAULT CURRENT_TIMESTAMP
                )""";
        String index = "CREATE INDEX IF NOT EXISTS idx_user_date ON activities(username, activity_date)";
        // added later: older databases get the new columns/table without losing data
        String essentialCol = "ALTER TABLE activities ADD COLUMN IF NOT EXISTS is_essential BOOLEAN DEFAULT FALSE";
        String startDay = "ALTER TABLE users ADD COLUMN IF NOT EXISTS start_day DATE";
        String essentialDays = """
                CREATE TABLE IF NOT EXISTS essential_days (
                    username VARCHAR(40) NOT NULL,
                    log_date DATE        NOT NULL,
                    PRIMARY KEY (username, log_date)
                )""";

        // try-with-resources: Connection and Statement are closed automatically,
        // even if an exception is thrown (like a built-in "finally")
        try (Connection con = getConnection(); Statement st = con.createStatement()) {
            st.executeUpdate(users);
            st.executeUpdate(activities);
            st.executeUpdate(index);
            st.executeUpdate(essentialCol);
            st.executeUpdate(startDay);
            st.executeUpdate(essentialDays);
        } catch (SQLException e) {
            throw new DataAccessException("Could not create tables", e);
        }
    }
}
