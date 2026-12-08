package com.wiremit.transfers.account;

import com.wiremit.transfers.auth.SessionCustomer;
import com.wiremit.transfers.common.InvalidInputException;
import com.wiremit.transfers.common.NotFoundException;
import com.wiremit.transfers.customer.Recipient;
import com.wiremit.transfers.customer.RecipientRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

/**
 * The signed-in customer's recipients. Every operation is scoped to the customer in the session, so another
 * customer's recipient looks exactly like one that doesn't exist: 404, never 403, never its data.
 */
@RestController
@Tag(name = "Recipients", description = "Signed-in customer's saved recipients (beyond the brief)")
public class RecipientController {

    private final RecipientRepository recipients;

    public RecipientController(RecipientRepository recipients) {
        this.recipients = recipients;
    }

    @GetMapping("/account/recipients")
    @Operation(summary = "Your saved recipients, by name")
    public List<RecipientResponse> list(@AuthenticationPrincipal SessionCustomer me) {
        return recipients.findByCustomer(me.id()).stream().map(RecipientResponse::from).toList();
    }

    @GetMapping("/account/recipients/{id}")
    @Operation(summary = "One of your recipients")
    public RecipientResponse get(@AuthenticationPrincipal SessionCustomer me, @PathVariable long id) {
        return RecipientResponse.from(recipients.find(me.id(), id).orElseThrow(() -> notFound(id)));
    }

    @PostMapping("/account/recipients")
    @Operation(summary = "Save a new recipient")
    public ResponseEntity<RecipientResponse> create(@AuthenticationPrincipal SessionCustomer me,
                                                    @Valid @RequestBody RecipientRequests.Create body) {
        requireCountry(body.countryCode());
        Recipient saved = recipients.insert(me.id(), body.fullName(), body.countryCode(), body.phone());
        return ResponseEntity.created(URI.create("/account/recipients/" + saved.id()))
                .body(RecipientResponse.from(saved));
    }

    @PutMapping("/account/recipients/{id}")
    @Operation(summary = "Edit a recipient; omit phone to keep the saved number")
    public RecipientResponse update(@AuthenticationPrincipal SessionCustomer me, @PathVariable long id,
                                    @Valid @RequestBody RecipientRequests.Update body) {
        requireCountry(body.countryCode());
        return recipients.update(me.id(), id, body.fullName(), body.countryCode(), body.phone())
                .map(RecipientResponse::from)
                .orElseThrow(() -> notFound(id));
    }

    @DeleteMapping("/account/recipients/{id}")
    @Operation(summary = "Remove a recipient; past transfers to them are kept")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal SessionCustomer me, @PathVariable long id) {
        if (!recipients.delete(me.id(), id)) {
            throw notFound(id);
        }
        return ResponseEntity.noContent().build();
    }

    private static void requireCountry(String code) {
        if (!RecipientRequests.isCountry(code)) {
            throw new InvalidInputException("countryCode", "Choose a country");
        }
    }

    private static NotFoundException notFound(long id) {
        return new NotFoundException("Recipient " + id + " not found");
    }
}
