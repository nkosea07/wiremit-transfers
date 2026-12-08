package com.wiremit.transfers.auth;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class AbsoluteSessionTimeoutFilterTest {

    static final Instant NOW = Instant.parse("2026-12-08T18:00:00Z");

    final AbsoluteSessionTimeoutFilter filter =
            new AbsoluteSessionTimeoutFilter(Duration.ofHours(8), Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void endsASessionThatStartedMoreThanEightHoursAgo() throws Exception {
        MockHttpSession session = sessionSignedInAt(NOW.minus(Duration.ofHours(8)));

        filter.doFilter(requestWith(session), new MockHttpServletResponse(), new MockFilterChain());

        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void keepsAYoungerSession() throws Exception {
        MockHttpSession session = sessionSignedInAt(NOW.minus(Duration.ofHours(7).plusMinutes(59)));

        filter.doFilter(requestWith(session), new MockHttpServletResponse(), new MockFilterChain());

        assertThat(session.isInvalid()).isFalse();
    }

    @Test
    void leavesSessionsWithoutASignInAlone() throws Exception {
        MockHttpSession anonymous = new MockHttpSession(); // e.g. only holds a CSRF token

        filter.doFilter(requestWith(anonymous), new MockHttpServletResponse(), new MockFilterChain());

        assertThat(anonymous.isInvalid()).isFalse();
    }

    private static MockHttpSession sessionSignedInAt(Instant signedInAt) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionManager.SIGNED_IN_AT, signedInAt);
        return session;
    }

    private static MockHttpServletRequest requestWith(MockHttpSession session) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/account");
        request.setSession(session);
        return request;
    }
}
