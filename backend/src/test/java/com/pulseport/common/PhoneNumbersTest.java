package com.pulseport.common;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class PhoneNumbersTest {

    @ParameterizedTest
    @ValueSource(strings = {"9876543210", " 98765 43210 ", "98765-43210", "+91 98765 43210", "+919876543210", "919876543210",
            "09876543210", "(+91) 98765.43210"})
    void writtenFormsBecomeTenDigits(String phone) {
        assertThat(PhoneNumbers.normalize(phone)).isEqualTo("9876543210");
    }

    @Test
    void anythingElseStaysAsTypedForValidation() {
        assertThat(PhoneNumbers.normalize(null)).isNull();
        assertThat(PhoneNumbers.normalize("")).isEmpty();
        assertThat(PhoneNumbers.normalize("12345")).isEqualTo("12345");
        assertThat(PhoneNumbers.normalize("98765abc10")).isEqualTo("98765abc10");
        assertThat(PhoneNumbers.normalize("+1 415 555 0100")).isEqualTo("14155550100");
    }
}
