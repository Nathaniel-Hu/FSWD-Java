package com.nathanielhu.fswd.limits;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;

/**
 * Allows each visitor (IP address) a number of attempts within a period, e.g. 5 in 15 minutes.
 * Each attempt stops counting once it's older than the period. Refused attempts don't count,
 * so trying again too early doesn't make the wait longer.
 *
 * <p>The attempts are kept in memory: restarting the app clears them, and if the app ever runs
 * on several servers, each one counts separately.
 */
public class AttemptLimiter {

    private final int maxAttempts;
    private final Duration period;
    private final Clock clock;

    // When each visitor's recent attempts were made, oldest first
    private final Map<String, Deque<Instant>> attempts = new HashMap<>();
    private Instant nextCleanup = Instant.MIN;

    public AttemptLimiter(int maxAttempts, Duration period, Clock clock) {
        if (maxAttempts < 1 || !period.isPositive()) {
            throw new IllegalArgumentException("A limit needs at least 1 attempt and a period longer than 0");
        }
        this.maxAttempts = maxAttempts;
        this.period = period;
        this.clock = clock;
    }

    /**
     * Counts an attempt, or returns false if the visitor has none left. Call this before the
     * action, and {@link #giveBack} afterwards if it shouldn't count after all. (Counting
     * afterwards would let someone make many attempts at the same moment.)
     */
    public synchronized boolean tryAttempt(String ipAddress) {
        removeOldAttempts();
        if (!waitTime(ipAddress).isZero()) {
            return false;
        }
        attempts.computeIfAbsent(visitor(ipAddress), key -> new ArrayDeque<>()).addLast(clock.instant());
        return true;
    }

    /** Un-counts the visitor's latest attempt. The earlier ones still count. */
    public synchronized void giveBack(String ipAddress) {
        Deque<Instant> times = attempts.get(visitor(ipAddress));
        if (times != null) {
            times.pollLast();
        }
    }

    /** How long until the visitor can make another attempt; zero if they can right now. */
    public synchronized Duration waitTime(String ipAddress) {
        Deque<Instant> times = attempts.get(visitor(ipAddress));
        if (times == null) {
            return Duration.ZERO;
        }
        removeOld(times);
        return (times.size() < maxAttempts)
                ? Duration.ZERO
                : Duration.between(clock.instant(), times.peekFirst().plus(period));
    }

    /** The wait time for showing on a page: whole minutes, rounded up, or null if there's no wait. */
    public Long waitMinutes(String ipAddress) {
        Duration wait = waitTime(ipAddress);
        return wait.isZero() ? null : wait.plusMinutes(1).minusNanos(1).toMinutes();
    }

    private void removeOld(Deque<Instant> times) {
        Instant now = clock.instant();
        while (!times.isEmpty() && !times.peekFirst().plus(period).isAfter(now)) {
            times.removeFirst();
        }
    }

    // Forgets visitors without recent attempts (at most once a minute), so the map doesn't keep growing
    private void removeOldAttempts() {
        Instant now = clock.instant();
        if (now.isBefore(nextCleanup)) {
            return;
        }
        nextCleanup = now.plus(Duration.ofMinutes(1));
        attempts.values().removeIf(times -> {
            removeOld(times);
            return times.isEmpty();
        });
    }

    // With IPv6, one connection gets a whole block of addresses (the first 8 bytes are the same),
    // so the block counts as one visitor. Otherwise they could switch address for each attempt.
    private static String visitor(String ipAddress) {
        if (ipAddress == null || !ipAddress.contains(":")) {
            return String.valueOf(ipAddress);
        }
        try {
            byte[] bytes = InetAddress.getByName(ipAddress).getAddress();
            return (bytes.length == 16) ? HexFormat.of().formatHex(Arrays.copyOf(bytes, 8)) : ipAddress;
        } catch (UnknownHostException e) {
            return ipAddress;
        }
    }
}
