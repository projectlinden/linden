package io.github.projectlinden.api.security;

import io.github.projectlinden.api.logging.CorrelationIdFilter;
import io.github.projectlinden.core.post.PhotoSize;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * At most {@value #MAX_BODY_BYTES} bytes per request body – before anything else reads it (decided 2026-12-31). Without
 * it, Spring would read a body of any size into memory before a rule like "a glimt is at most 64 KB" ever runs, and a
 * few huge requests could take the server down.
 *
 * <p>Never trusts {@code Content-Length} alone (threat model 5): a request that announces too much is refused at once;
 * every other body is read here, at most one byte past the limit, and refused if it goes over – also one sent in
 * chunks, without any {@code Content-Length}. What passes is handed on unchanged.
 *
 * <p>Runs right after {@link CorrelationIdFilter} (so the answer carries a correlation id) and before Spring Security
 * (so nobody, logged in or not, can send a huge body).
 *
 * <p>The one exception: a photo upload ({@code PUT /api/v1/posts/…/files/{position}/preview|full}) may be as large as
 * its size allows – 256 KB for a preview, 8 MB for a full photo ({@link PhotoSize#maxBytes()}). Read into memory the
 * same way, so the 8 MB is also the most one request can cost.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class RequestBodyLimitFilter extends OncePerRequestFilter {

    /**
     * A sealed glimt of 64 KB is about 88 KB as Base64 text in JSON – this leaves room for the rest of the request.
     */
    public static final int MAX_BODY_BYTES = 128 * 1024;

    private static final Logger LOGGER = LoggerFactory.getLogger(RequestBodyLimitFilter.class);

    /**
     * A photo upload's address – the last part names the size, and with it the limit.
     */
    private static final Pattern PHOTO_UPLOAD = Pattern.compile("^/api/v1/posts/[^/]+/files/[^/]+/(preview|full)$");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        int limit = limitFor(request);
        if (request.getContentLengthLong() > limit) {
            refuse(response);
            return;
        }
        byte[] body = request.getInputStream().readNBytes(limit + 1);
        if (body.length > limit) {
            refuse(response);
            return;
        }
        chain.doFilter(new AlreadyReadBody(request, body), response);
    }

    /**
     * {@value #MAX_BODY_BYTES} bytes – or, for a photo upload, what its size allows.
     */
    private static int limitFor(HttpServletRequest request) {
        if (!"PUT".equals(request.getMethod())) {
            return MAX_BODY_BYTES;
        }
        Matcher upload = PHOTO_UPLOAD.matcher(request.getRequestURI());
        if (!upload.matches()) {
            return MAX_BODY_BYTES;
        }
        return "preview".equals(upload.group(1)) ? PhotoSize.PREVIEW.maxBytes() : PhotoSize.FULL.maxBytes();
    }

    /**
     * 413 in the same Problem Details shape as every other error (ApiExceptionHandler) – written here by hand, because
     * the request never reaches Spring MVC. Neither the answer nor the log says how large the body was.
     */
    private static void refuse(HttpServletResponse response) throws IOException {
        LOGGER.debug("Request body too large");
        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);   // only letters, digits and dashes
        response.setStatus(HttpStatus.CONTENT_TOO_LARGE.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("""
                {"type":"about:blank","title":"Request too large","status":413,\
                "detail":"This request is too large.","code":"request_too_large"%s}"""
                .formatted(correlationId == null ? "" : ",\"correlationId\":\"" + correlationId + "\""));
    }

    /**
     * The request with its body already read – everything after this filter reads these bytes, as if from the network.
     */
    private static final class AlreadyReadBody extends HttpServletRequestWrapper {

        private final byte[] body;

        AlreadyReadBody(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream bytes = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public int read() {
                    return bytes.read();
                }

                @Override
                public int read(byte[] buffer, int offset, int length) {
                    return bytes.read(buffer, offset, length);
                }

                @Override
                public boolean isFinished() {
                    return bytes.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener listener) {
                    throw new UnsupportedOperationException("The body is already read – no asynchronous reading");
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            String encoding = Objects.requireNonNullElse(getCharacterEncoding(), StandardCharsets.UTF_8.name());
            return new BufferedReader(new InputStreamReader(getInputStream(), Charset.forName(encoding)));
        }

        @Override
        public int getContentLength() {
            return body.length;
        }

        @Override
        public long getContentLengthLong() {
            return body.length;
        }
    }
}
