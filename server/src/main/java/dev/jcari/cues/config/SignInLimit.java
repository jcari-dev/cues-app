package dev.jcari.cues.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

/** Refuses sign-ins from an address that failed too often this minute. Counts live in memory only. */
class SignInLimit extends OncePerRequestFilter {

    static final int FAILURES_PER_MINUTE = 20;

    private final Clock clock;
    private final Map<String, Integer> failures = new ConcurrentHashMap<>();
    private long minute;

    SignInLimit(Clock clock) {
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        return authorization == null || !authorization.regionMatches(true, 0, "Basic", 0, 5);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long now = clock.millis() / 60_000;
        synchronized (this) {
            if (now != minute) {
                failures.clear();
                minute = now;
            }
        }
        if (failures.getOrDefault(request.getRemoteAddr(), 0) >= FAILURES_PER_MINUTE) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            return;
        }
        chain.doFilter(request, response);
        if (response.getStatus() == HttpStatus.UNAUTHORIZED.value()) {
            failures.merge(request.getRemoteAddr(), 1, Integer::sum);
        }
    }
}
