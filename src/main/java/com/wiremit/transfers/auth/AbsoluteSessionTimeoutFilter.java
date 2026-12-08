package com.wiremit.transfers.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Ends a session a fixed time after sign-in, however active it is. (The idle timeout, spring.session.timeout,
 * only ends sessions that go quiet; without this, a busy or stolen session could live for ever.)
 * The request then continues as signed-out, so protected endpoints answer 401.
 */
public class AbsoluteSessionTimeoutFilter extends OncePerRequestFilter {

    private final Duration lifetime;
    private final Clock clock;

    public AbsoluteSessionTimeoutFilter(Duration lifetime, Clock clock) {
        this.lifetime = lifetime;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        HttpSession session = request.getSession(false);
        if (session != null) {
            Instant signedInAt = (Instant) session.getAttribute(SessionManager.SIGNED_IN_AT);
            if (SessionManager.isPastAbsoluteLifetime(signedInAt, lifetime, clock.instant())) {
                session.invalidate();
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }
}
