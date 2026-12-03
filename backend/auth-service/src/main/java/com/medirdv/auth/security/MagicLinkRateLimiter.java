package com.medirdv.auth.security;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class MagicLinkRateLimiter {
    private static final int LIMIT = 10;
    private static final int MAX_CLIENTS = 10000;
    private static final long WINDOW_SECONDS = 60;
    private final Map<String, Window> windows = new HashMap<>();

    public synchronized boolean allow(String client, Instant now) {
        windows.entrySet().removeIf(entry -> !now.isBefore(entry.getValue().start().plusSeconds(WINDOW_SECONDS)));
        Window window = windows.get(client);
        if (window == null) {
            if (windows.size() >= MAX_CLIENTS) return false;
            windows.put(client, new Window(now, 1));
            return true;
        }
        if (window.count() >= LIMIT) return false;
        windows.put(client, new Window(window.start(), window.count() + 1));
        return true;
    }

    private record Window(Instant start, int count) { }
}
