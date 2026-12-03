package com.ecofootprint.web;

import com.ecofootprint.db.ActivityRepository;
import com.ecofootprint.service.DailyEssentials;
import com.ecofootprint.threads.CommunityStatsWorker;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * The web server, built on the HTTP server that ships with the JDK
 * (com.sun.net.httpserver) - no Spring, no Tomcat.
 *
 * [Unit III - Multithreading] A fixed thread pool of 8 worker threads handles
 * requests, so several users can be served at the same time.
 */
public class WebServer {

    private final HttpServer server;
    private final ExecutorService pool;

    public WebServer(int port, ActivityRepository repo, CommunityStatsWorker stats) throws IOException {
        server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        pool = Executors.newFixedThreadPool(8, r -> {
            Thread t = new Thread(r);
            t.setName("http-worker-" + t.getId());
            return t;
        });
        server.setExecutor(pool);

        DailyEssentials essentials = new DailyEssentials(repo);   // one shared instance: its lock covers every thread

        server.createContext("/api/factors", new Handlers.FactorsHandler());
        server.createContext("/api/activities", new Handlers.ActivitiesHandler(repo, stats, essentials));
        server.createContext("/api/summary", new Handlers.SummaryHandler(repo, essentials));
        server.createContext("/api/history", new Handlers.HistoryHandler(repo, essentials));
        server.createContext("/api/insights", new Handlers.InsightsHandler(repo, essentials));
        server.createContext("/api/goal", new Handlers.GoalHandler(repo));
        server.createContext("/api/estimate", new Handlers.EstimateHandler());
        server.createContext("/api/community", new Handlers.CommunityHandler(stats));
        server.createContext("/api/health", new Handlers.HealthHandler());
        server.createContext("/", new StaticHandler());
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(1);
        pool.shutdown();
        try {
            if (!pool.awaitTermination(3, TimeUnit.SECONDS)) {
                pool.shutdownNow();
            }
        } catch (InterruptedException e) {
            pool.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
