package com.wiremit.transfers.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Starts and refreshes server-side sessions. The browser only ever holds an opaque session id in an
 * HttpOnly cookie; who is signed in, and since when, live in the database.
 */
@Component
public class SessionManager {

    /** When the customer signed in; AbsoluteSessionTimeoutFilter ends the session a fixed time after this. */
    static final String SIGNED_IN_AT = "wiremit.signedInAt";

    private final SecurityContextRepository securityContexts = new HttpSessionSecurityContextRepository();
    private final CsrfTokenRepository csrfTokens;
    private final FindByIndexNameSessionRepository<?> sessions;
    private final Clock clock;

    public SessionManager(CsrfTokenRepository csrfTokens, FindByIndexNameSessionRepository<?> sessions, Clock clock) {
        this.csrfTokens = csrfTokens;
        this.sessions = sessions;
        this.clock = clock;
    }

    public void signIn(long customerId, HttpServletRequest request, HttpServletResponse response) {
        request.getSession(); // make sure there is a session to rotate
        rotate(request, response);

        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(
                new SessionCustomer(customerId), null, AuthorityUtils.createAuthorityList("ROLE_CUSTOMER"));
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContexts.saveContext(context, request, response);

        request.getSession().setAttribute(SIGNED_IN_AT, clock.instant());
    }

    /**
     * After a password (or email) change: every other session of this customer ends, so a stolen session
     * stops working, and the current session gets a new id.
     */
    public void afterCredentialsChanged(long customerId, HttpServletRequest request, HttpServletResponse response) {
        String currentSessionId = request.getSession().getId();
        sessions.findByPrincipalName(String.valueOf(customerId)).keySet().stream()
                .filter(sessionId -> !sessionId.equals(currentSessionId))
                .forEach(sessions::deleteById);
        rotate(request, response);
    }

    /**
     * New session id (an id that was seen before is now worthless: no session fixation) and a new CSRF
     * token (one fetched before signing in can't be reused after).
     */
    private void rotate(HttpServletRequest request, HttpServletResponse response) {
        request.changeSessionId();
        csrfTokens.saveToken(csrfTokens.generateToken(request), request, response);
    }

    static boolean isPastAbsoluteLifetime(Instant signedInAt, Duration lifetime, Instant now) {
        return signedInAt != null && !now.isBefore(signedInAt.plus(lifetime));
    }
}
