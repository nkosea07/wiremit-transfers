package com.wiremit.transfers.transfer;

import com.wiremit.transfers.common.IdempotencyKeyReusedException;
import com.wiremit.transfers.common.InvalidTransferException;
import com.wiremit.transfers.common.NotFoundException;
import com.wiremit.transfers.common.TransferNotCancellableException;
import com.wiremit.transfers.customer.CustomerRepository;
import com.wiremit.transfers.customer.RecipientRepository;
import com.wiremit.transfers.fee.FeeCalculator;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class TransferService {

    private static final Pattern VALID_KEY = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    private final TransferRepository transfers;
    private final CustomerRepository customers;
    private final RecipientRepository recipients;
    private final IdempotencyKeyRepository idempotencyKeys;
    private final TransactionTemplate transactions;

    public TransferService(TransferRepository transfers, CustomerRepository customers,
                           RecipientRepository recipients, IdempotencyKeyRepository idempotencyKeys,
                           TransactionTemplate transactions) {
        this.transfers = transfers;
        this.customers = customers;
        this.recipients = recipients;
        this.idempotencyKeys = idempotencyKeys;
        this.transactions = transactions;
    }

    /**
     * Creates a transfer. With an Idempotency-Key, a repeat of the same request returns the transfer it
     * already created (replayed = true) instead of creating a second one.
     * idempotencyKey may be null: the header is optional.
     */
    public CreatedTransfer create(CreateTransferRequest request, String idempotencyKey) {
        if (idempotencyKey != null && !VALID_KEY.matcher(idempotencyKey).matches()) {
            throw new InvalidTransferException("Idempotency-Key",
                    "Idempotency-Key must be 1-64 characters: letters, digits, '-' or '_'");
        }
        // Each attempt is one transaction. If a concurrent request with the same key saves it first, our
        // key insert fails on the primary key, and that rolls back the transfer we inserted too. Running
        // once more then finds the winner's key and replays it (or rejects a different body with 422).
        try {
            return transactions.execute(status -> createOnce(request, idempotencyKey));
        } catch (DuplicateKeyException concurrentDuplicate) {
            return transactions.execute(status -> createOnce(request, idempotencyKey));
        }
    }

    private CreatedTransfer createOnce(CreateTransferRequest request, String idempotencyKey) {
        if (idempotencyKey == null) {
            return new CreatedTransfer(createTransfer(request), false);
        }

        String requestHash = requestHash(request);
        Optional<IdempotencyKeyRepository.StoredKey> stored =
                idempotencyKeys.find(request.customerId(), idempotencyKey);
        if (stored.isPresent()) {
            if (!stored.get().requestHash().equals(requestHash)) {
                throw new IdempotencyKeyReusedException();
            }
            return new CreatedTransfer(get(stored.get().transferId()), true);
        }

        Transfer transfer = createTransfer(request);
        idempotencyKeys.insert(request.customerId(), idempotencyKey, requestHash, transfer.id());
        return new CreatedTransfer(transfer, false);
    }

    private Transfer createTransfer(CreateTransferRequest request) {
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

    /**
     * SHA-256 of the request in a canonical form, so 100, 100.0 and 100.00 count as the same request.
     * stripTrailingZeros + toPlainString turns all three into "100".
     */
    static String requestHash(CreateTransferRequest request) {
        String canonical = request.customerId() + "|" + request.recipientId() + "|"
                + request.amount().stripTrailingZeros().toPlainString();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available in the JDK", e);
        }
    }

    public Transfer get(long id) {
        return transfers.findById(id)
                .orElseThrow(() -> new NotFoundException("Transfer " + id + " not found"));
    }

    public Transfer cancel(long id) {
        return transfers.transition(id, TransferStatus.CANCELLED).orElseThrow(() -> {
            // Nothing was updated. The lookup only chooses the error; it never changes data.
            Transfer existing = get(id); // throws NotFoundException -> 404
            // It exists, so the state machine refused the move from its current status -> 409.
            return new TransferNotCancellableException(id, existing.status().name());
        });
    }

    /** One of this customer's transfers. Another customer's transfer is reported as not found, never shown. */
    public Transfer getForCustomer(long customerId, long id) {
        return transfers.findById(id)
                .filter(transfer -> transfer.customerId() == customerId)
                .orElseThrow(() -> new NotFoundException("Transfer " + id + " not found"));
    }

    /** Cancel, but only one of this customer's own transfers. Ownership never changes, so checking first is safe. */
    public Transfer cancelForCustomer(long customerId, long id) {
        getForCustomer(customerId, id);
        return cancel(id);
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
