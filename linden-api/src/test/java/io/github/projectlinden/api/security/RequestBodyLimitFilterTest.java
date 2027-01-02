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
    private static final int TWO_HUNDRED_FIFTY_SIX_KB = 256 * 1024;
    private static final String PREVIEW_UPLOAD = "/api/v1/posts/7e3a9c51-2b4d-4f6e-8a1c-3d5e7f9b0a2c/files/1/preview";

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

    // Threat model 5 for photos: a preview may be 256 KB – counted while reading, whatever the phone announces
    @Test
    @DisplayName("a photo preview over 256 KB without any Content-Length → 413, and nothing behind the filter runs")
    void upload_previewOver256KB_withoutContentLength_returns413_andStoresNothing() throws Exception {
        // given
        MockHttpServletRequest tooLarge = chunked("PUT", PREVIEW_UPLOAD, new byte[TWO_HUNDRED_FIFTY_SIX_KB + 1]);
        MockHttpServletRequest atTheLimit = chunked("PUT", PREVIEW_UPLOAD, new byte[TWO_HUNDRED_FIFTY_SIX_KB]);

        // when
        filter.doFilter(tooLarge, response, chain);

        // then
        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(bodyBehindTheFilter.get()).as("the body behind the filter").isNull();

        // control – exactly 256 KB passes: the upload's own limit, not the 128 KB of every other request
        MockHttpServletResponse passed = new MockHttpServletResponse();
        filter.doFilter(atTheLimit, passed, chain);
        assertThat(passed.getStatus()).isEqualTo(200);
        assertThat(bodyBehindTheFilter.get()).hasSize(TWO_HUNDRED_FIFTY_SIX_KB);
    }

    private static MockHttpServletRequest chunked(byte[] body) {
        return chunked("POST", "/api/v1/circles", body);
    }

    /**
     * A request whose body arrives in chunks: the server doesn't know its length in advance.
     */
    private static MockHttpServletRequest chunked(String method, String uri, byte[] body) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri) {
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
