package com.ecofootprint.threads;

import com.ecofootprint.db.ActivityRepository;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * [Unit III - Multithreading: creating a thread by extending Thread]
 *
 * Runs in the background and recalculates the community leaderboard every
 * 30 seconds, so web requests just read a ready-made snapshot instead of
 * running a heavy GROUP BY query each time.
 *
 * Thread life cycle here:
 *   NEW (constructed) -> RUNNABLE (start()) -> TIMED_WAITING (sleep)
 *   -> RUNNABLE ... -> TERMINATED (after interrupt() on shutdown).
 *
 * - setDaemon(true): the JVM won't wait for this thread when exiting.
 * - setPriority(MIN_PRIORITY): it's less important than serving users.
 * - interrupt(): Main calls it on shutdown; sleep() then throws
 *   InterruptedException and the loop ends cleanly.
 * - volatile + synchronized: makes the snapshot safely visible to the
 *   web-server threads that read it.
 */
public class CommunityStatsWorker extends Thread {

    private static final long REFRESH_MS = 30_000;

    private final ActivityRepository repository;
    private volatile Map<String, Object> snapshot = new LinkedHashMap<>();
    private int refreshCount = 0;

    public CommunityStatsWorker(ActivityRepository repository) {
        super("community-stats-worker");           // thread name
        this.repository = repository;
        setDaemon(true);
        setPriority(Thread.MIN_PRIORITY);
    }

    @Override
    public void run() {
        System.out.println("[" + getName() + "] started, priority " + getPriority());
        while (!isInterrupted()) {
            try {
                refresh();
                Thread.sleep(REFRESH_MS);
            } catch (InterruptedException e) {
                // sleep() clears the interrupt flag, so set it again and leave the loop
                Thread.currentThread().interrupt();
            } catch (RuntimeException e) {
                System.err.println("[" + getName() + "] refresh failed: " + e.getMessage());
            }
        }
        System.out.println("[" + getName() + "] stopped");
    }

    /** Can also be called directly (e.g. right after a new activity is logged). */
    public synchronized void refresh() {
        Map<String, Double> averages = repository.averageDailyByUser(7);
        List<Double> values = new ArrayList<>(averages.values());

        Map<String, Object> s = new LinkedHashMap<>();
        s.put("activeUsers", averages.size());
        s.put("communityAverage", values.isEmpty() ? 0 : round(values.stream()
                .mapToDouble(Double::doubleValue).average().orElse(0)));
        s.put("best", values.isEmpty() ? 0 : round(Collections.min(values)));

        List<Map<String, Object>> leaders = new ArrayList<>();
        int rank = 1;
        for (Map.Entry<String, Double> e : averages.entrySet()) {     // already sorted lowest first
            if (rank > 5) {
                break;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("rank", rank++);
            row.put("name", mask(e.getKey()));
            row.put("avgDaily", round(e.getValue()));
            leaders.add(row);
        }
        s.put("leaders", leaders);
        s.put("refreshCount", ++refreshCount);
        snapshot = s;
    }

    public Map<String, Object> getSnapshot() {
        return snapshot;
    }

    /** "bhavik" -> "bh****" so the leaderboard doesn't expose full names. */
    private static String mask(String name) {
        if (name.length() <= 2) {
            return name + "**";
        }
        return name.substring(0, 2) + "*".repeat(Math.min(4, name.length() - 2));
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
