package io.github.projectlinden.core.post;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNoException;

/**
 * The rules a glimt enforces on its own – no Spring, no database.
 */
class PostTest {

    private static final UUID POST_ID = UUID.fromString("7e3a9c51-2b4d-4f6e-8a1c-3d5e7f9b0a2c");
    private static final UUID CIRCLE_ID = UUID.fromString("5f0c2b7e-3d4a-4c1b-9e8f-1a2b3c4d5e6f");
    private static final UUID AUTHOR_ID = UUID.fromString("8b2d4f60-1a3c-4e5f-9b7d-2c4e6f8a0b1d");

    // The limit decided 2026-12-31, written as a number on purpose: a wrong constant must not pass unnoticed
    private static final int SIXTY_FOUR_KB = 64 * 1024;

    @Test
    @DisplayName("a sealed glimt of exactly 64 KB is fine; one byte more → 'too large', nothing to store")
    void new_withAPayloadOver64KB_isTooLarge() {
        // when + then
        assertThatNoException()
                .isThrownBy(() -> new Post(POST_ID, CIRCLE_ID, AUTHOR_ID, new byte[SIXTY_FOUR_KB], 0));
        assertThatExceptionOfType(PostTooLargeException.class)
                .isThrownBy(() -> new Post(POST_ID, CIRCLE_ID, AUTHOR_ID, new byte[SIXTY_FOUR_KB + 1], 0));
    }
}
