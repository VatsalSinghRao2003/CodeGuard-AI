package com.codeguard.auth;

import com.codeguard.common.CodeGuardProperties;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

@Component
public class LoginRateLimiter {
    private final int maxAttemptsPerMinute;
    private final ConcurrentHashMap<String, Deque<Instant>> attempts = new ConcurrentHashMap<>();

    public LoginRateLimiter(CodeGuardProperties properties) {
        this.maxAttemptsPerMinute = Math.max(5, properties.getSecurity().getLoginRateLimitPerMinute());
    }

    public boolean allow(String key) {
        Instant now = Instant.now();
        Instant cutoff = now.minusSeconds(60);
        Deque<Instant> window = attempts.computeIfAbsent(key == null ? "unknown" : key, k -> new ConcurrentLinkedDeque<>());
        synchronized (window) {
            while (!window.isEmpty() && window.peekFirst().isBefore(cutoff)) {
                window.pollFirst();
            }
            if (window.size() >= maxAttemptsPerMinute) {
                return false;
            }
            window.addLast(now);
            return true;
        }
    }
}
