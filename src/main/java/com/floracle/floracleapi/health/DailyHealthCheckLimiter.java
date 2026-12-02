package com.floracle.floracleapi.health;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Counts health checks per user per day so one person can't spend all our Kindwise credits.
 *
 * Kept in memory only: the counts RESET WHEN THE SERVER RESTARTS, and each server instance
 * keeps its own counts. A "day" is the server's local calendar day.
 *
 * Thread-safe. A slot is taken before calling Kindwise (tryAcquire) and handed back if the
 * call didn't succeed (release), so two calls at the same moment can't both slip past the cap,
 * and only successful calls stay counted.
 */
class DailyHealthCheckLimiter {

    private record Day(LocalDate date, int count) {}

    private final ConcurrentHashMap<UUID, Day> counts = new ConcurrentHashMap<>();
    private final int maxPerDay;
    private final Clock clock;

    DailyHealthCheckLimiter(int maxPerDay, Clock clock) {
        this.maxPerDay = maxPerDay;
        this.clock = clock;
    }

    /** Takes one of today's slots. False if the user has used them all. */
    boolean tryAcquire(UUID userId) {
        LocalDate today = LocalDate.now(clock);
        boolean[] taken = {false};
        counts.compute(userId, (id, day) -> {
            Day current = (day == null || !day.date().equals(today)) ? new Day(today, 0) : day;
            if (current.count() >= maxPerDay) return current;
            taken[0] = true;
            return new Day(today, current.count() + 1);
        });
        return taken[0];
    }

    /** Gives back a slot taken today, for a call that didn't succeed. */
    void release(UUID userId) {
        LocalDate today = LocalDate.now(clock);
        counts.computeIfPresent(userId, (id, day) ->
                day.date().equals(today) && day.count() > 0 ? new Day(today, day.count() - 1) : day);
    }
}
