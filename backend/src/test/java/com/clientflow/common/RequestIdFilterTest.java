package com.clientflow.common;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.FilterChain;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Unit tests for {@link RequestIdFilter} (Phase 3.1). No Spring context: the
 * filter is exercised directly with mock servlet objects so we can assert the
 * MDC/header behaviour deterministically.
 */
class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void generatesRequestIdWhenNoneSupplied() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> mdcDuringChain = new AtomicReference<>();

        FilterChain chain = (req, res) ->
                mdcDuringChain.set(MDC.get(RequestIdFilter.REQUEST_ID_MDC_KEY));

        filter.doFilter(request, response, chain);

        // A non-blank id is present in the MDC during the chain and echoed on the response.
        assertThat(mdcDuringChain.get()).isNotBlank();
        assertThat(response.getHeader(RequestIdFilter.REQUEST_ID_HEADER))
                .isEqualTo(mdcDuringChain.get());
        // And it is cleared afterwards so it cannot leak to the next request on this thread.
        assertThat(MDC.get(RequestIdFilter.REQUEST_ID_MDC_KEY)).isNull();
    }

    @Test
    void honoursSuppliedRequestIdHeader() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(RequestIdFilter.REQUEST_ID_HEADER, "abc-123_DEF");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> mdcDuringChain = new AtomicReference<>();

        FilterChain chain = (req, res) ->
                mdcDuringChain.set(MDC.get(RequestIdFilter.REQUEST_ID_MDC_KEY));

        filter.doFilter(request, response, chain);

        assertThat(mdcDuringChain.get()).isEqualTo("abc-123_DEF");
        assertThat(response.getHeader(RequestIdFilter.REQUEST_ID_HEADER)).isEqualTo("abc-123_DEF");
    }

    @Test
    void sanitizesUnsafeCharactersInSuppliedId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        // Newline / control chars must be stripped to prevent log injection.
        request.addHeader(RequestIdFilter.REQUEST_ID_HEADER, "id\r\nINJECTED level=ERROR");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> mdcDuringChain = new AtomicReference<>();

        FilterChain chain = (req, res) ->
                mdcDuringChain.set(MDC.get(RequestIdFilter.REQUEST_ID_MDC_KEY));

        filter.doFilter(request, response, chain);

        String captured = mdcDuringChain.get();
        assertThat(captured).doesNotContain("\n").doesNotContain("\r").doesNotContain(" ");
        // Unsafe chars (CR, LF, space, '=') are stripped; the safe characters survive.
        assertThat(captured).isEqualTo("idINJECTEDlevelERROR");
    }

    @Test
    void fallsBackToGeneratedIdWhenSuppliedIdIsBlank() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(RequestIdFilter.REQUEST_ID_HEADER, "   ");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> mdcDuringChain = new AtomicReference<>();

        FilterChain chain = (req, res) ->
                mdcDuringChain.set(MDC.get(RequestIdFilter.REQUEST_ID_MDC_KEY));

        filter.doFilter(request, response, chain);

        assertThat(mdcDuringChain.get()).isNotBlank();
    }
}
