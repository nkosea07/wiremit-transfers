package com.wiremit.transfers.account;

import com.wiremit.transfers.auth.AuthService;
import com.wiremit.transfers.auth.RateLimiter;
import com.wiremit.transfers.auth.SessionCustomer;
import com.wiremit.transfers.auth.SessionManager;
import com.wiremit.transfers.common.NotFoundException;
import com.wiremit.transfers.customer.CustomerRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in customer's own account. The customer always comes from the session, never from the request. */
@RestController
@Tag(name = "Account", description = "Signed-in customer's account (beyond the brief)")
public class AccountController {

    private final CustomerRepository customers;
    private final AuthService auth;
    private final SessionManager sessions;
    private final RateLimiter passwordCheckLimiter;

    public AccountController(CustomerRepository customers, AuthService auth, SessionManager sessions,
                             @Qualifier("signInRateLimiter") RateLimiter passwordCheckLimiter) {
        this.customers = customers;
        this.auth = auth;
        this.sessions = sessions;
        this.passwordCheckLimiter = passwordCheckLimiter;
    }

    @GetMapping("/account")
    @Operation(summary = "Your account details")
    public AccountResponse get(@AuthenticationPrincipal SessionCustomer me) {
        return customers.findById(me.id())
                .map(AccountResponse::from)
                .orElseThrow(() -> new NotFoundException("Account not found"));
    }

    @PutMapping("/account")
    @Operation(summary = "Update your name and phone number")
    public AccountResponse updateDetails(@AuthenticationPrincipal SessionCustomer me,
                                         @Valid @RequestBody AccountRequests.UpdateDetails body) {
        return AccountResponse.from(customers.updateDetails(me.id(), body.fullName(), body.phone()));
    }

    @PutMapping("/account/email")
    @Operation(summary = "Change your sign-in email (needs your current password)")
    public AccountResponse changeEmail(@AuthenticationPrincipal SessionCustomer me,
                                       @Valid @RequestBody AccountRequests.ChangeEmail body,
                                       HttpServletRequest request, HttpServletResponse response) {
        passwordCheckLimiter.check("password-check:" + me.id());
        auth.verifyCurrentPassword(me.id(), body.currentPassword());
        AccountResponse updated = AccountResponse.from(auth.changeEmail(me.id(), body.email()));
        sessions.afterCredentialsChanged(me.id(), request, response);
        return updated;
    }

    @PutMapping("/account/password")
    @Operation(summary = "Change your password; signs out your other sessions")
    public ResponseEntity<Void> changePassword(@AuthenticationPrincipal SessionCustomer me,
                                               @Valid @RequestBody AccountRequests.ChangePassword body,
                                               HttpServletRequest request, HttpServletResponse response) {
        passwordCheckLimiter.check("password-check:" + me.id());
        auth.verifyCurrentPassword(me.id(), body.currentPassword());
        auth.changePassword(me.id(), body.newPassword());
        sessions.afterCredentialsChanged(me.id(), request, response);
        return ResponseEntity.noContent().build();
    }
}
