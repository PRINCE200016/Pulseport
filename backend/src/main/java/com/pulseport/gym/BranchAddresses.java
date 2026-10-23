package com.pulseport.gym;

import java.util.Locale;

/** The one-line address shown to visitors and members: "address, city", without repeating the city. */
public final class BranchAddresses {

    private BranchAddresses() {}

    /** null when the branch has neither; the city is left out when the address already ends with it. */
    public static String full(Branch branch) {
        String address = trimmed(branch.getAddress());
        String city = trimmed(branch.getCity());
        if (address == null) {
            return city;
        }
        if (city == null || address.toLowerCase(Locale.ROOT).replaceAll("[\\s,.]+$", "").endsWith(city.toLowerCase(Locale.ROOT))) {
            return address;
        }
        return address + ", " + city;
    }

    private static String trimmed(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
