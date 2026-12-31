package io.github.projectlinden.api.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link RequestBodyLimitFilter} – no Spring context, just a simulated request. That the app really
 * runs it in front of the controllers is checked in {@code PostControllerTest}.
 */
class RequestBodyLimitFilterTest {

    // The limit decided 2026-12-31, written as a number on purpose: a wrong constant must not pass unnoticed
    private static final int ONE_HUNDRED_TWENTY_EIGHT_KB = 128 * 1024;

    private final RequestBodyLimitFilter filter = new RequestBodyLimitFilter();
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    /**
     * The body the rest of the app read, or null if the request never got past the filter.
     */
    private final AtomicReference<byte[]> bodyBehindTheFilter = new AtomicReference<>();
    private final FilterChain chain = (request, _) -> bodyBehindTheFilter.set(request.getInputStream().readAllBytes());

    // Threat model 5: a body sent in chunks has no Content-Length at all – it is counted while reading
    @Test
    @DisplayName("over 128 KB without any Content-Length (sent in chunks) → 413, and nothing behind the filter runs")
    void aBodyOverTheLimit_withoutContentLength_isRefused() throws Exception {
        // given
        MockHttpServletRequest request = chunked(new byte[ONE_HUNDRED_TWENTY_EIGHT_KB + 1]);

        // when
        filter.doFilter(request, response, chain);

        // then
        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(response.getContentAsString()).contains("\"code\":\"request_too_large\"");
        assertThat(bodyBehindTheFilter.get()).as("the body behind the filter").isNull();
    }

    @Test
    @DisplayName("exactly 128 KB, also without Content-Length → passes, and the app reads the same bytes")
    void aBodyAtTheLimit_passesUnchanged() throws Exception {
        // given
        byte[] body = new byte[ONE_HUNDRED_TWENTY_EIGHT_KB];
        body[0] = 1;
        body[body.length - 1] = 2;
        MockHttpServletRequest request = chunked(body);

        // when
        filter.doFilter(request, response, chain);

        // then
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(bodyBehindTheFilter.get()).as("the body behind the filter").isEqualTo(body);
    }

    /**
     * A POST whose body arrives in chunks: the server doesn't know its length in advance.
     */
    private static MockHttpServletRequest chunked(byte[] body) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/circles") {
            @Override
            public int getContentLength() {
                return -1;
            }

            @Override
            public long getContentLengthLong() {
                return -1;
            }
        };
        request.setContent(body);
        return request;
    }
}
