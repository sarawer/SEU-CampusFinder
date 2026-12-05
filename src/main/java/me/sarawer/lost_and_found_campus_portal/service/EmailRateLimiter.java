package me.sarawer.lost_and_found_campus_portal.service;

import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

@Service
public class EmailRateLimiter {

    private static final int MAX_TRACKED_KEYS = 10_000;
    private static final long EMAIL_WINDOW_MS = Duration.ofMinutes(15).toMillis();
    private static final long IP_WINDOW_MS = Duration.ofHours(1).toMillis();
    private static final int EMAIL_LIMIT = 3;
    private static final int IP_LIMIT = 30;

    private final Map<String, Deque<Long>> emailRequests = new LinkedHashMap<>(16, 0.75f, true);
    private final Map<String, Deque<Long>> ipRequests = new LinkedHashMap<>(16, 0.75f, true);

    public synchronized boolean allowSend(String email, String ipAddress) {
        long now = System.currentTimeMillis();
        String normalizedEmail = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        String normalizedIp = ipAddress == null || ipAddress.isBlank() ? "unknown" : ipAddress;

        Deque<Long> emailTimes = emailRequests.get(normalizedEmail);
        Deque<Long> ipTimes = ipRequests.get(normalizedIp);
        prune(emailTimes, now - EMAIL_WINDOW_MS);
        prune(ipTimes, now - IP_WINDOW_MS);

        if (size(emailTimes) >= EMAIL_LIMIT || size(ipTimes) >= IP_LIMIT) {
            return false;
        }

        emailRequests.computeIfAbsent(normalizedEmail, ignored -> new ArrayDeque<>()).addLast(now);
        ipRequests.computeIfAbsent(normalizedIp, ignored -> new ArrayDeque<>()).addLast(now);
        trim(emailRequests);
        trim(ipRequests);
        return true;
    }

    private static void prune(Deque<Long> times, long cutoff) {
        if (times == null) return;
        while (!times.isEmpty() && times.peekFirst() <= cutoff) {
            times.removeFirst();
        }
    }

    private static int size(Deque<Long> times) {
        return times == null ? 0 : times.size();
    }

    private static void trim(Map<String, Deque<Long>> requests) {
        Iterator<String> keys = requests.keySet().iterator();
        while (requests.size() > MAX_TRACKED_KEYS && keys.hasNext()) {
            keys.next();
            keys.remove();
        }
    }
}
