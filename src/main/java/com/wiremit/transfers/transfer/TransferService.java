package com.wiremit.transfers.transfer;

import com.wiremit.transfers.common.InvalidTransferException;
import com.wiremit.transfers.common.NotFoundException;
import com.wiremit.transfers.common.TransferNotCancellableException;
import com.wiremit.transfers.customer.CustomerRepository;
import com.wiremit.transfers.customer.RecipientRepository;
import com.wiremit.transfers.fee.FeeCalculator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class TransferService {

    private final TransferRepository transfers;
    private final CustomerRepository customers;
    private final RecipientRepository recipients;

    public TransferService(TransferRepository transfers, CustomerRepository customers,
                           RecipientRepository recipients) {
        this.transfers = transfers;
        this.customers = customers;
        this.recipients = recipients;
    }

    @Transactional
    public Transfer create(CreateTransferRequest request) {
        long customerId = request.customerId();
        long recipientId = request.recipientId();

        // An unknown id in the body is invalid input (400), not a missing resource (404).
        if (!customers.exists(customerId)) {
            throw new InvalidTransferException("customerId", "customer " + customerId + " does not exist");
        }
        // Same message whether the recipient is missing or someone else's: never reveal the owner.
        if (!recipients.belongsToCustomer(recipientId, customerId)) {
            throw new InvalidTransferException("recipientId",
                    "recipient " + recipientId + " is not a saved recipient of customer " + customerId);
        }

        BigDecimal fee = FeeCalculator.calculateFee(request.amount());
        BigDecimal total = request.amount().add(fee);
        return transfers.insert(customerId, recipientId, request.amount(), fee, total);
    }

    public Transfer get(long id) {
        return transfers.findById(id)
                .orElseThrow(() -> new NotFoundException("Transfer " + id + " not found"));
    }

    public Transfer cancel(long id) {
        return transfers.cancelIfPending(id).orElseThrow(() -> {
            // Nothing was updated. The lookup only chooses the error; it never changes data.
            Transfer existing = get(id); // throws NotFoundException -> 404
            return new TransferNotCancellableException(id, existing.status().name());
        });
    }

    /** status may be null, meaning all statuses. */
    public List<Transfer> listForCustomer(long customerId, TransferStatus status) {
        // Here the customer id is in the URL path, so unknown means 404.
        if (!customers.exists(customerId)) {
            throw new NotFoundException("Customer " + customerId + " not found");
        }
        return transfers.findByCustomer(customerId, status);
    }
}
