package com.ecofootprint;

import com.ecofootprint.db.ActivityRepository;
import com.ecofootprint.db.DatabaseManager;
import com.ecofootprint.db.JdbcActivityRepository;
import com.ecofootprint.threads.CommunityStatsWorker;
import com.ecofootprint.web.WebServer;

/**
 * Entry point of the Eco Footprint web application.
 *
 * [Unit II - Packages] The code is split into packages by responsibility:
 *   com.ecofootprint.model      - Activity class hierarchy, interfaces, factors
 *   com.ecofootprint.service    - calculation, rating, tips
 *   com.ecofootprint.exception  - custom exceptions
 *   com.ecofootprint.db         - JDBC database access
 *   com.ecofootprint.threads    - background thread
 *   com.ecofootprint.web        - HTTP server and REST API
 *   com.ecofootprint.desktop    - Swing desktop version
 */
public class Main {

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        String dbPath = System.getenv().getOrDefault("DB_PATH", "./data/ecofootprint");

        DatabaseManager db = new DatabaseManager(dbPath);
        ActivityRepository repo = new JdbcActivityRepository(db);

        CommunityStatsWorker stats = new CommunityStatsWorker(repo);
        stats.start();                                   // NEW -> RUNNABLE

        WebServer server = new WebServer(port, repo, stats);
        server.start();

        // Runs when the program is stopped (Ctrl+C or the host shutting down)
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("Shutting down...");
            stats.interrupt();                           // ask the worker thread to stop
            server.stop();
        }, "shutdown-hook"));

        System.out.println("Eco Footprint running at http://localhost:" + port);
    }
}
