package com.wiremit.transfers.transfer;

import com.wiremit.transfers.common.IdempotencyKeyReusedException;
import com.wiremit.transfers.common.InvalidTransferException;
import com.wiremit.transfers.common.NotFoundException;
import com.wiremit.transfers.common.TransferNotCancellableException;
import com.wiremit.transfers.customer.CustomerRepository;
import com.wiremit.transfers.customer.RecipientRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    @Mock
    TransferRepository transfers;
    @Mock
    CustomerRepository customers;
    @Mock
    RecipientRepository recipients;
    @Mock
    IdempotencyKeyRepository idempotencyKeys;
    @Mock
    TransactionTemplate transactions;

    @InjectMocks
    TransferService service;

    @BeforeEach
    void runTransactionCallbacksDirectly() {
        // No database here: the "transaction" just runs the code inside it.
        lenient().when(transactions.execute(any()))
                .thenAnswer(invocation -> invocation.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
    }

    // ---------- create ----------

    @Test
    void createRejectsUnknownCustomer() {
        when(customers.exists(99)).thenReturn(false);

        assertThatThrownBy(() -> service.create(request(99, 1, "100.00"), null))
                .isInstanceOf(InvalidTransferException.class)
                .hasMessage("customer 99 does not exist")
                .extracting("field").isEqualTo("customerId");
        verify(transfers, never()).insert(anyLong(), anyLong(), any(), any(), any());
    }

    @Test
    void createRejectsRecipientOfAnotherCustomerWithoutNamingTheOwner() {
        when(customers.exists(1)).thenReturn(true);
        when(recipients.belongsToCustomer(3, 1)).thenReturn(false);

        assertThatThrownBy(() -> service.create(request(1, 3, "100.00"), null))
                .isInstanceOf(InvalidTransferException.class)
                .hasMessage("recipient 3 is not a saved recipient of customer 1")
                .extracting("field").isEqualTo("recipientId");
        verify(transfers, never()).insert(anyLong(), anyLong(), any(), any(), any());
    }

    @ParameterizedTest(name = "amount {0} -> fee {1}, total {2}")
    @CsvSource({
            "100.00,  3.00,  103.00",
            "10.00,   2.00,  12.00",    // minimum fee
            "1000.00, 30.00, 1030.00",
            "500.50,  15.02, 515.52",   // HALF_UP
    })
    void createPricesTheTransferAndSavesIt(String amount, String fee, String total) {
        when(customers.exists(1)).thenReturn(true);
        when(recipients.belongsToCustomer(2, 1)).thenReturn(true);
        Transfer saved = transfer(1, 2, amount, fee, total);
        when(transfers.insert(1, 2, new BigDecimal(amount), new BigDecimal(fee), new BigDecimal(total)))
                .thenReturn(saved);

        CreatedTransfer created = service.create(request(1, 2, amount), null);

        assertThat(created.transfer()).isSameAs(saved);
        assertThat(created.replayed()).isFalse();
    }

    // ---------- create with Idempotency-Key ----------

    @ParameterizedTest
    @ValueSource(strings = {"", "has space", "slash/inside", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
    void malformedIdempotencyKeyIsRejectedBeforeAnyDatabaseWork(String key) {
        assertThatThrownBy(() -> service.create(request(1, 2, "100.00"), key))
                .isInstanceOf(InvalidTransferException.class)
                .extracting("field").isEqualTo("Idempotency-Key");
        verifyNoInteractions(transactions, idempotencyKeys, transfers);
    }

    @Test
    void newKeyCreatesTheTransferAndRemembersTheKey() {
        CreateTransferRequest request = request(1, 2, "100.00");
        when(idempotencyKeys.find(1, "key-1")).thenReturn(Optional.empty());
        when(customers.exists(1)).thenReturn(true);
        when(recipients.belongsToCustomer(2, 1)).thenReturn(true);
        Transfer saved = transfer(1, 2, "100.00", "3.00", "103.00");
        when(transfers.insert(1, 2, new BigDecimal("100.00"), new BigDecimal("3.00"), new BigDecimal("103.00")))
                .thenReturn(saved);

        CreatedTransfer created = service.create(request, "key-1");

        assertThat(created.transfer()).isSameAs(saved);
        assertThat(created.replayed()).isFalse();
        verify(idempotencyKeys).insert(1, "key-1", TransferService.requestHash(request), saved.id());
    }

    @Test
    void sameKeyAndSameRequestReplaysTheOriginalTransfer() {
        CreateTransferRequest request = request(1, 2, "100.00");
        Transfer original = transfer(1, 2, "100.00", "3.00", "103.00");
        when(idempotencyKeys.find(1, "key-1")).thenReturn(Optional.of(
                new IdempotencyKeyRepository.StoredKey(TransferService.requestHash(request), original.id())));
        when(transfers.findById(original.id())).thenReturn(Optional.of(original));

        CreatedTransfer created = service.create(request, "key-1");

        assertThat(created.transfer()).isSameAs(original);
        assertThat(created.replayed()).isTrue();
        verify(transfers, never()).insert(anyLong(), anyLong(), any(), any(), any());
    }

    @Test
    void sameKeyWithADifferentRequestIsRejected() {
        when(idempotencyKeys.find(1, "key-1")).thenReturn(Optional.of(
                new IdempotencyKeyRepository.StoredKey(TransferService.requestHash(request(1, 2, "100.00")), 13)));

        assertThatThrownBy(() -> service.create(request(1, 2, "200.00"), "key-1"))
                .isInstanceOf(IdempotencyKeyReusedException.class)
                .hasMessage("Idempotency-Key was already used with a different request");
        verify(transfers, never()).insert(anyLong(), anyLong(), any(), any(), any());
    }

    @Test
    void losingAConcurrentRaceOnTheKeyRetriesAndReplaysTheWinner() {
        CreateTransferRequest request = request(1, 2, "100.00");
        Transfer winner = transfer(1, 2, "100.00", "3.00", "103.00");
        // First attempt: key not there yet, so we insert a transfer, but the key insert loses the race.
        // Second attempt: the winner's key is now visible.
        when(idempotencyKeys.find(1, "key-1")).thenReturn(Optional.empty(), Optional.of(
                new IdempotencyKeyRepository.StoredKey(TransferService.requestHash(request), winner.id())));
        when(customers.exists(1)).thenReturn(true);
        when(recipients.belongsToCustomer(2, 1)).thenReturn(true);
        when(transfers.insert(anyLong(), anyLong(), any(), any(), any()))
                .thenReturn(transfer(1, 2, "100.00", "3.00", "103.00"));
        doThrow(new DuplicateKeyException("duplicate key")).when(idempotencyKeys)
                .insert(anyLong(), anyString(), anyString(), anyLong());
        when(transfers.findById(winner.id())).thenReturn(Optional.of(winner));

        CreatedTransfer created = service.create(request, "key-1");

        assertThat(created.transfer()).isSameAs(winner);
        assertThat(created.replayed()).isTrue();
    }

    @Test
    void requestHashIgnoresTrailingZerosButNotRealDifferences() {
        String hash = TransferService.requestHash(request(1, 2, "100.00"));

        assertThat(TransferService.requestHash(request(1, 2, "100"))).isEqualTo(hash);
        assertThat(TransferService.requestHash(request(1, 2, "100.0"))).isEqualTo(hash);
        assertThat(TransferService.requestHash(request(1, 2, "100.01"))).isNotEqualTo(hash);
        assertThat(TransferService.requestHash(request(1, 3, "100.00"))).isNotEqualTo(hash);
        assertThat(hash).hasSize(64);
    }

    // ---------- get ----------

    @Test
    void getUnknownIdThrowsNotFound() {
        when(transfers.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(99))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Transfer 99 not found");
    }

    // ---------- cancel ----------

    @Test
    void cancelReturnsTheRowTheAtomicUpdateChanged() {
        Transfer cancelled = transfer(1, 2, "100.00", "3.00", "103.00");
        when(transfers.transition(13, TransferStatus.CANCELLED)).thenReturn(Optional.of(cancelled));

        assertThat(service.cancel(13)).isSameAs(cancelled);
        verify(transfers, never()).findById(anyLong());
    }

    @Test
    void cancelOfNonPendingTransferThrowsConflictWithItsStatus() {
        Transfer paid = new Transfer(7, 1, 2, new BigDecimal("100.00"), new BigDecimal("3.00"),
                new BigDecimal("103.00"), TransferStatus.PAID, Instant.now(), Instant.now());
        when(transfers.transition(7, TransferStatus.CANCELLED)).thenReturn(Optional.empty());
        when(transfers.findById(7)).thenReturn(Optional.of(paid));

        assertThatThrownBy(() -> service.cancel(7))
                .isInstanceOf(TransferNotCancellableException.class)
                .hasMessage("Transfer 7 is PAID and cannot be cancelled");
    }

    @Test
    void cancelOfUnknownTransferThrowsNotFound() {
        when(transfers.transition(99, TransferStatus.CANCELLED)).thenReturn(Optional.empty());
        when(transfers.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cancel(99)).isInstanceOf(NotFoundException.class);
    }

    // ---------- listForCustomer ----------

    @Test
    void listForUnknownCustomerThrowsNotFound() {
        when(customers.exists(99)).thenReturn(false);

        assertThatThrownBy(() -> service.listForCustomer(99, null))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Customer 99 not found");
        verify(transfers, never()).findByCustomer(anyLong(), any());
    }

    // ---------- helpers ----------

    static CreateTransferRequest request(long customerId, long recipientId, String amount) {
        return new CreateTransferRequest(customerId, recipientId, new BigDecimal(amount));
    }

    static Transfer transfer(long customerId, long recipientId, String amount, String fee, String total) {
        return new Transfer(13, customerId, recipientId, new BigDecimal(amount), new BigDecimal(fee),
                new BigDecimal(total), TransferStatus.PENDING, Instant.now(), Instant.now());
    }
}
