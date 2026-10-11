package com.pulseport.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClientIpResolverTest {

    private static MockHttpServletRequest request(String forwardedFor) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.9");
        if (forwardedFor != null) {
            request.addHeader("X-Forwarded-For", forwardedFor);
        }
        return request;
    }

    @Test
    void oneTrustedProxyUsesTheRightMostEntry() {
        ClientIpResolver resolver = new ClientIpResolver(1);

        assertThat(resolver.resolve(request("203.0.113.5"))).isEqualTo("203.0.113.5");
        // The client forged the left part; only the entry our proxy appended counts
        assertThat(resolver.resolve(request("1.2.3.4, 203.0.113.5"))).isEqualTo("203.0.113.5");
        assertThat(resolver.resolve(request("9.9.9.9, 8.8.8.8 ,203.0.113.5"))).isEqualTo("203.0.113.5");
    }

    @Test
    void twoTrustedProxiesSkipTheInnerProxy() {
        ClientIpResolver resolver = new ClientIpResolver(2);

        assertThat(resolver.resolve(request("1.2.3.4, 203.0.113.5, 76.76.21.1"))).isEqualTo("203.0.113.5");
        // Fewer entries than hops: the left-most entry is the best available
        assertThat(resolver.resolve(request("203.0.113.5"))).isEqualTo("203.0.113.5");
    }

    @Test
    void withoutTheHeaderTheSocketAddressIsUsed() {
        assertThat(new ClientIpResolver(1).resolve(request(null))).isEqualTo("10.0.0.9");
        assertThat(new ClientIpResolver(1).resolve(request("  "))).isEqualTo("10.0.0.9");
    }

    @Test
    void rejectsAnInvalidHopCount() {
        assertThatThrownBy(() -> new ClientIpResolver(0)).isInstanceOf(IllegalArgumentException.class);
    }
}
