package com.wiremit.transfers.transfer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static com.wiremit.transfers.transfer.TransferStatus.CANCELLED;
import static com.wiremit.transfers.transfer.TransferStatus.FAILED;
import static com.wiremit.transfers.transfer.TransferStatus.PAID;
import static com.wiremit.transfers.transfer.TransferStatus.PENDING;
import static org.assertj.core.api.Assertions.assertThat;

class TransferStatusTest {

    @ParameterizedTest(name = "{0} -> {1}: {2}")
    @CsvSource({
            // from,     to,        allowed
            "PENDING,   PENDING,   false",
            "PENDING,   PAID,      true",
            "PENDING,   FAILED,    true",
            "PENDING,   CANCELLED, true",

            "PAID,      PENDING,   false",
            "PAID,      PAID,      false",
            "PAID,      FAILED,    false",
            "PAID,      CANCELLED, false",

            "FAILED,    PENDING,   false",
            "FAILED,    PAID,      false",
            "FAILED,    FAILED,    false",
            "FAILED,    CANCELLED, false",

            "CANCELLED, PENDING,   false",
            "CANCELLED, PAID,      false",
            "CANCELLED, FAILED,    false",
            "CANCELLED, CANCELLED, false",
    })
    void everyTransitionIsExplicitlyAllowedOrForbidden(TransferStatus from, TransferStatus to, boolean allowed) {
        assertThat(from.canTransitionTo(to)).isEqualTo(allowed);
    }

    @Test
    void allowedSourcesAreDerivedFromTheTransitions() {
        assertThat(TransferStatus.allowedSourcesOf(CANCELLED)).containsExactly(PENDING);
        assertThat(TransferStatus.allowedSourcesOf(PAID)).containsExactly(PENDING);
        assertThat(TransferStatus.allowedSourcesOf(FAILED)).containsExactly(PENDING);
        assertThat(TransferStatus.allowedSourcesOf(PENDING)).isEmpty();
    }
}
