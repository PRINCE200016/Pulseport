package com.pulseport.gym;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** D52: the one-line branch address never repeats the city. */
class BranchAddressesTest {

    private static String full(String address, String city) {
        return BranchAddresses.full(Branch.builder().address(address).city(city).build());
    }

    @Test
    void joinsAddressAndCityOnce() {
        assertThat(full("12 MG Road", "Pune")).isEqualTo("12 MG Road, Pune");
        assertThat(full("Main Road, Pune", "Pune")).isEqualTo("Main Road, Pune");
        assertThat(full("Main Road, pune.", "Pune")).isEqualTo("Main Road, pune.");
        assertThat(full("  ", "Pune")).isEqualTo("Pune");
        assertThat(full("12 MG Road", null)).isEqualTo("12 MG Road");
        assertThat(full(null, null)).isNull();
    }
}
