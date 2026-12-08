package com.wiremit.transfers.common;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class PhoneNumbersTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "+263 77 400 0011  | +263774000011",
            "+263-77-400-0011  | +263774000011",
            "(+263) 774.000.011| +263774000011",
            "'   '             | ",
    })
    void removesSpacesAndPunctuationPeopleType(String typed, String stored) {
        assertThat(PhoneNumbers.normalize(typed)).isEqualTo(stored);
    }

    @ParameterizedTest
    @CsvSource({
            "+263774000011, •••• 0011",
            "+27820000012,  •••• 0012",
            "123,           ••••",
    })
    void masksAllButTheLastFourDigits(String phone, String masked) {
        assertThat(PhoneNumbers.mask(phone)).isEqualTo(masked);
    }
}
