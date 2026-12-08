package com.wiremit.transfers.transfer;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@Tag(name = "Transfers")
public class TransferController {

    private final TransferService service;

    public TransferController(TransferService service) {
        this.service = service;
    }

    @PostMapping("/transfers")
    @Operation(summary = "Create a transfer",
            description = "Checks the customer exists and owns the recipient, prices the transfer "
                    + "(3% fee, minimum USD 2.00) and saves it as PENDING.")
    @ApiResponse(responseCode = "201", description = "Created; Location header points to the new transfer")
    @ApiResponse(responseCode = "400", description = "Invalid body, unknown customer, recipient not owned "
            + "by the customer, or amount outside 10.00-1000.00 / more than 2 decimals", content = @Content(
            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<TransferResponse> create(@Valid @RequestBody CreateTransferRequest request) {
        Transfer transfer = service.create(request);
        // Relative Location, so it stays correct behind the /api proxy.
        return ResponseEntity.created(URI.create("/transfers/" + transfer.id()))
                .body(TransferResponse.from(transfer));
    }

    @GetMapping("/transfers/{id}")
    @Operation(summary = "Get one transfer")
    @ApiResponse(responseCode = "200", description = "The transfer")
    @ApiResponse(responseCode = "400", description = "The id is not a number", content = @Content(
            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "No transfer with this id", content = @Content(
            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public TransferResponse get(@PathVariable long id) {
        return TransferResponse.from(service.get(id));
    }

    @PatchMapping("/transfers/{id}/cancel")
    @Operation(summary = "Cancel a PENDING transfer",
            description = "Atomic: of two simultaneous cancels, exactly one succeeds.")
    @ApiResponse(responseCode = "200", description = "Cancelled; the transfer with status CANCELLED")
    @ApiResponse(responseCode = "404", description = "No transfer with this id", content = @Content(
            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "The transfer is not PENDING (PAID, FAILED or CANCELLED)", content = @Content(
            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public TransferResponse cancel(@PathVariable long id) {
        return TransferResponse.from(service.cancel(id));
    }

    @GetMapping("/customers/{customerId}/transfers")
    @Operation(summary = "List a customer's transfers, newest first")
    @ApiResponse(responseCode = "200", description = "The transfers, newest first")
    @ApiResponse(responseCode = "400", description = "Unknown status value", content = @Content(
            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "No customer with this id", content = @Content(
            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public List<TransferResponse> listForCustomer(
            @PathVariable long customerId,
            @Parameter(description = "Optional status filter, case-insensitive",
                    schema = @Schema(allowableValues = {"PENDING", "PAID", "FAILED", "CANCELLED"}))
            @RequestParam(required = false) String status) {
        TransferStatus filter = TransferStatus.fromFilter(status); // invalid value -> 400
        return service.listForCustomer(customerId, filter).stream()
                .map(TransferResponse::from)
                .toList();
    }
}
