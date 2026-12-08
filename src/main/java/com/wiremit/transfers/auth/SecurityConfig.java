package com.wiremit.transfers.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;

import java.time.Clock;
import java.time.Duration;

/**
 * Two separate rule sets:
 * <ol>
 *   <li>The customer API (/auth/**, /account/**): signed-in customers with server-side sessions,
 *       CSRF protection on every state-changing request, and rate-limited sign-in and sign-up.</li>
 *   <li>The brief's transfers API (everything else): unchanged and public, as the brief's assumption 6
 *       ("no auth in v1") requires. No cookies or sessions are used there, so CSRF does not apply.</li>
 * </ol>
 */
@Configuration
public class SecurityConfig {

    /** A session ends this long after sign-in, however active. The idle timeout is spring.session.timeout. */
    static final Duration ABSOLUTE_SESSION_LIFETIME = Duration.ofHours(8);

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** Argon2id, with Spring Security's recommended parameters (16 MiB memory, 2 iterations). */
    @Bean
    PasswordEncoder passwordEncoder() {
        return Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    /** The CSRF token lives in the server-side session, so it is tied to that session. */
    @Bean
    CsrfTokenRepository csrfTokenRepository() {
        return new HttpSessionCsrfTokenRepository();
    }

    /** Sign-in attempts per email + IP address, and current-password checks per customer. */
    @Bean
    RateLimiter signInRateLimiter(Clock clock) {
        return new RateLimiter(5, Duration.ofMinutes(15), clock);
    }

    /** New accounts per IP address. */
    @Bean
    RateLimiter registrationRateLimiter(Clock clock) {
        return new RateLimiter(5, Duration.ofHours(1), clock);
    }

    @Bean
    @Order(1)
    SecurityFilterChain customerApi(HttpSecurity http, CsrfTokenRepository csrfTokens,
                                    SecurityProblemHandler problems, Clock clock) throws Exception {
        http.securityMatcher("/auth/**", "/account/**")
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/auth/csrf").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/register", "/auth/login").permitAll()
                        .anyRequest().authenticated())
                // On for sign-in and sign-up too, so another site can't sign a victim in to an attacker's account.
                .csrf(csrf -> csrf.csrfTokenRepository(csrfTokens))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(problems)
                        .accessDeniedHandler(problems))
                // POST /auth/logout (with the CSRF token) invalidates the session and clears the cookie.
                .logout(logout -> logout
                        .logoutUrl("/auth/logout")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                .addFilterBefore(new AbsoluteSessionTimeoutFilter(ABSOLUTE_SESSION_LIFETIME, clock),
                        AnonymousAuthenticationFilter.class)
                .requestCache(AbstractHttpConfigurer::disable)   // an API: no "redirect back after login"
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable);
        return http.build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain transfersApi(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable);
        return http.build();
    }
}
