package com.wiremit.transfers.transfer;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
public class TransferController {

    private final TransferService service;

    public TransferController(TransferService service) {
        this.service = service;
    }

    @PostMapping("/transfers")
    public ResponseEntity<TransferResponse> create(@Valid @RequestBody CreateTransferRequest request) {
        Transfer transfer = service.create(request);
        // Relative Location, so it stays correct behind the /api proxy.
        return ResponseEntity.created(URI.create("/transfers/" + transfer.id()))
                .body(TransferResponse.from(transfer));
    }

    @GetMapping("/transfers/{id}")
    public TransferResponse get(@PathVariable long id) {
        return TransferResponse.from(service.get(id));
    }

    @PatchMapping("/transfers/{id}/cancel")
    public TransferResponse cancel(@PathVariable long id) {
        return TransferResponse.from(service.cancel(id));
    }
}
