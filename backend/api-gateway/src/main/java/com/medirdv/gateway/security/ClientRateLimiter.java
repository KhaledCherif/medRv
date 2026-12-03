package com.medirdv.gateway.security;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class ClientRateLimiter {
    private static final int LIMIT = 60;
    private static final int MAX_CLIENTS = 10000;
    private final Map<String, Window> clients = new HashMap<>();
    public synchronized boolean allow(String client, Instant now) {
        clients.entrySet().removeIf(entry -> !now.isBefore(entry.getValue().start().plusSeconds(60)));
        Window window = clients.get(client);
        if (window == null) {
            if (clients.size() >= MAX_CLIENTS) return false;
            clients.put(client, new Window(now, 1)); return true;
        }
        if (window.count() >= LIMIT) return false;
        clients.put(client, new Window(window.start(), window.count() + 1)); return true;
    }
    private record Window(Instant start, int count) { }
}
