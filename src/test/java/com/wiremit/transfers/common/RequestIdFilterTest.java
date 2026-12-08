package com.wiremit.transfers.common;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequestIdFilterTest {

    final RequestIdFilter filter = new RequestIdFilter();

    @Test
    void generatesAnIdWhenTheRequestHasNone() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(new MockHttpServletRequest("GET", "/health"), response, (req, res) -> {});

        String id = response.getHeader(RequestIdFilter.HEADER);
        assertThat(UUID.fromString(id)).isNotNull(); // a valid UUID
    }

    @Test
    void echoesAnIncomingIdUnchangedAndExposesItToLogsDuringTheRequest() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/health");
        request.addHeader(RequestIdFilter.HEADER, "client-abc-123");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> seenByLogs = new AtomicReference<>();

        filter.doFilter(request, response, (req, res) -> seenByLogs.set(MDC.get(RequestIdFilter.MDC_KEY)));

        assertThat(response.getHeader(RequestIdFilter.HEADER)).isEqualTo("client-abc-123");
        assertThat(seenByLogs.get()).isEqualTo("client-abc-123");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "this-id-is-far-too-long-to-be-accepted-as-a-request-id-0123456789", // 65 chars
            "bad id with spaces",
            "fake\nlog line",
    })
    void replacesAnIdThatIsTooLongOrUnsafe(String incoming) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/health");
        request.addHeader(RequestIdFilter.HEADER, incoming);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {});

        String id = response.getHeader(RequestIdFilter.HEADER);
        assertThat(id).isNotEqualTo(incoming);
        assertThat(UUID.fromString(id)).isNotNull();
    }

    @Test
    void clearsTheIdAfterTheRequestEvenWhenItFails() {
        assertThatThrownBy(() -> filter.doFilter(new MockHttpServletRequest("GET", "/x"),
                new MockHttpServletResponse(), (req, res) -> {
                    throw new IllegalStateException("boom");
                }))
                .isInstanceOf(IllegalStateException.class);

        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
    }
}
