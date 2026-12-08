package com.wiremit.transfers.transfer;

import com.wiremit.transfers.auth.SessionCustomer;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

/**
 * Transfers for the signed-in customer: the same rules as the brief's /transfers API, but the customer is
 * taken from the session, so nobody can send as, list, or cancel for another customer.
 * Transfers are recorded as PENDING; no payment provider is connected.
 */
@RestController
@Tag(name = "Account transfers", description = "Signed-in customer's transfers (beyond the brief)")
public class AccountTransferController {

    private final TransferService service;

    public AccountTransferController(TransferService service) {
        this.service = service;
    }

    @GetMapping("/account/transfers")
    @Operation(summary = "Your transfers, newest first")
    public List<TransferResponse> list(@AuthenticationPrincipal SessionCustomer me,
                                       @Parameter(description = "Optional status filter, case-insensitive")
                                       @RequestParam(required = false) String status) {
        TransferStatus filter = TransferStatus.fromFilter(status);
        return service.listForCustomer(me.id(), filter).stream().map(TransferResponse::from).toList();
    }

    @GetMapping("/account/transfers/{id}")
    @Operation(summary = "One of your transfers")
    public TransferResponse get(@AuthenticationPrincipal SessionCustomer me, @PathVariable long id) {
        return TransferResponse.from(service.getForCustomer(me.id(), id));
    }

    @PostMapping("/account/transfers")
    @Operation(summary = "Create a transfer to one of your recipients (recorded as PENDING)")
    public ResponseEntity<TransferResponse> create(
            @AuthenticationPrincipal SessionCustomer me,
            @Valid @RequestBody AccountTransferRequest body,
            @RequestHeader(name = TransferController.IDEMPOTENCY_KEY, required = false) String idempotencyKey) {
        CreateTransferRequest request = new CreateTransferRequest(me.id(), body.recipientId(), body.amount());
        CreatedTransfer created = service.create(request, idempotencyKey);
        ResponseEntity.BodyBuilder response =
                ResponseEntity.created(URI.create("/account/transfers/" + created.transfer().id()));
        if (created.replayed()) {
            response.header(TransferController.IDEMPOTENT_REPLAYED, "true");
        }
        return response.body(TransferResponse.from(created.transfer()));
    }

    @PatchMapping("/account/transfers/{id}/cancel")
    @Operation(summary = "Cancel one of your PENDING transfers")
    public TransferResponse cancel(@AuthenticationPrincipal SessionCustomer me, @PathVariable long id) {
        return TransferResponse.from(service.cancelForCustomer(me.id(), id));
    }
}
