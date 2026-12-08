package com.wiremit.transfers.transfer;

import com.wiremit.transfers.common.InvalidTransferException;
import com.wiremit.transfers.common.NotFoundException;
import com.wiremit.transfers.common.TransferNotCancellableException;
import com.wiremit.transfers.customer.CustomerRepository;
import com.wiremit.transfers.customer.RecipientRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    @Mock
    TransferRepository transfers;
    @Mock
    CustomerRepository customers;
    @Mock
    RecipientRepository recipients;

    @InjectMocks
    TransferService service;

    // ---------- create ----------

    @Test
    void createRejectsUnknownCustomer() {
        when(customers.exists(99)).thenReturn(false);

        assertThatThrownBy(() -> service.create(request(99, 1, "100.00")))
                .isInstanceOf(InvalidTransferException.class)
                .hasMessage("customer 99 does not exist")
                .extracting("field").isEqualTo("customerId");
        verify(transfers, never()).insert(anyLong(), anyLong(), any(), any(), any());
    }

    @Test
    void createRejectsRecipientOfAnotherCustomerWithoutNamingTheOwner() {
        when(customers.exists(1)).thenReturn(true);
        when(recipients.belongsToCustomer(3, 1)).thenReturn(false);

        assertThatThrownBy(() -> service.create(request(1, 3, "100.00")))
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

        assertThat(service.create(request(1, 2, amount))).isSameAs(saved);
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
        when(transfers.cancelIfPending(13)).thenReturn(Optional.of(cancelled));

        assertThat(service.cancel(13)).isSameAs(cancelled);
        verify(transfers, never()).findById(anyLong());
    }

    @Test
    void cancelOfNonPendingTransferThrowsConflictWithItsStatus() {
        Transfer paid = new Transfer(7, 1, 2, new BigDecimal("100.00"), new BigDecimal("3.00"),
                new BigDecimal("103.00"), TransferStatus.PAID, Instant.now(), Instant.now());
        when(transfers.cancelIfPending(7)).thenReturn(Optional.empty());
        when(transfers.findById(7)).thenReturn(Optional.of(paid));

        assertThatThrownBy(() -> service.cancel(7))
                .isInstanceOf(TransferNotCancellableException.class)
                .hasMessage("Transfer 7 is PAID and cannot be cancelled");
    }

    @Test
    void cancelOfUnknownTransferThrowsNotFound() {
        when(transfers.cancelIfPending(99)).thenReturn(Optional.empty());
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
