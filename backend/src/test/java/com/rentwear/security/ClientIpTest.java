package com.rentwear.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class ClientIpTest {
    private final MockHttpServletRequest request = new MockHttpServletRequest();

    ClientIpTest() {
        request.setRemoteAddr("10.0.0.7");
        request.addHeader("X-Forwarded-For", "6.6.6.6");
    }

    @Test
    void noHeaderConfigured_remoteAddr_evenIfClientSendsCloudflareHeader() {
        request.addHeader("CF-Connecting-IP", "6.6.6.6");
        assertThat(new ClientIp("").of(request)).isEqualTo("10.0.0.7");
    }

    @Test
    void headerConfigured_usesIt_missingOrBlankFallsBackToRemoteAddr() {
        ClientIp prod = new ClientIp("CF-Connecting-IP");
        assertThat(prod.of(request)).isEqualTo("10.0.0.7");
        request.addHeader("CF-Connecting-IP", " ");
        assertThat(prod.of(request)).isEqualTo("10.0.0.7");
        request.removeHeader("CF-Connecting-IP");
        request.addHeader("CF-Connecting-IP", "113.22.4.10");
        assertThat(prod.of(request)).isEqualTo("113.22.4.10");
    }
}
