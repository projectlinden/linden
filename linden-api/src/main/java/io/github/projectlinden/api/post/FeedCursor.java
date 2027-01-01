package io.github.projectlinden.api.post;

import io.github.projectlinden.core.post.FeedPosition;

import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The feed's cursor as the phone sees it: an opaque text ({@code next}, sent back as {@code after}) – inside only a
 * position, the last glimt's time and id (decided 2026-12-31). Opaque so the phone never builds or edits one, and so
 * its inside can change later; not secret – it names nothing the caller can't already see, and which circle is read
 * never comes from it (threat model 7). Parsed strictly: anything but a cursor this class made is refused.
 */
final class FeedCursor {

    /** Far more than a real cursor needs (about 60 characters) – a longer text is refused before it is decoded. */
    private static final int MAX_LENGTH = 100;

    /** Inside: microseconds since 1970, a dot, the glimt's id in its one written form. */
    private static final Pattern INSIDE = Pattern.compile(
            "(\\d{1,19})\\.([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})");

    private FeedCursor() {
    }

    /**
     * The cursor for a position – Base64 for URLs, without padding.
     */
    static String encode(FeedPosition position) {
        long micros = ChronoUnit.MICROS.between(Instant.EPOCH, position.createdAt());
        String inside = micros + "." + position.postId();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(inside.getBytes(StandardCharsets.US_ASCII));
    }

    /**
     * The position inside a cursor the phone sent back.
     *
     * @throws InvalidCursorException if it is not exactly a cursor {@link #encode} made – too long, not Base64, or
     *                                anything else inside
     */
    static FeedPosition decode(String cursor) {
        if (cursor.isEmpty() || cursor.length() > MAX_LENGTH) {
            throw new InvalidCursorException();
        }
        String inside;
        try {
            inside = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.US_ASCII);
        } catch (IllegalArgumentException notBase64) {
            throw new InvalidCursorException();
        }
        Matcher parts = INSIDE.matcher(inside);
        if (!parts.matches()) {
            throw new InvalidCursorException();
        }
        try {
            long micros = Long.parseLong(parts.group(1));
            Instant createdAt = Instant.EPOCH.plus(micros, ChronoUnit.MICROS);
            return new FeedPosition(createdAt, UUID.fromString(parts.group(2)));
        } catch (ArithmeticException | DateTimeException | NumberFormatException outOfRange) {
            throw new InvalidCursorException();
        }
    }
}
