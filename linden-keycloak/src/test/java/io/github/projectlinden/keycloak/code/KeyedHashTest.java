package io.github.projectlinden.keycloak.code;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KeyedHashTest {

    // Fake test keys – 32 bytes each, never used anywhere but here.
    private static final byte[] FAKE_KEY = "fake-code-key-000-000-000-000-00".getBytes(StandardCharsets.UTF_8);
    private static final byte[] OTHER_FAKE_KEY = "fake-code-key-111-111-111-111-11".getBytes(StandardCharsets.UTF_8);

    @Test
    void hash_isTheSameForTheSameCodeAndKey() {
        KeyedHash hasher = new KeyedHash(FAKE_KEY);

        assertThat(hasher.hash("482913")).isEqualTo(hasher.hash("482913"));
    }

    @Test
    void hash_differsForAnotherCode() {
        KeyedHash hasher = new KeyedHash(FAKE_KEY);

        assertThat(hasher.hash("482913")).isNotEqualTo(hasher.hash("482914"));
    }

    @Test
    void hash_differsForAnotherKey() {
        // Without the key, a stored hash is worthless – even all million codes tried can't be matched to it.
        assertThat(new KeyedHash(FAKE_KEY).hash("482913")).isNotEqualTo(new KeyedHash(OTHER_FAKE_KEY).hash("482913"));
    }

    @Test
    void hash_isNotTheCodeItself() {
        byte[] hash = new KeyedHash(FAKE_KEY).hash("482913");

        assertThat(new String(hash, StandardCharsets.ISO_8859_1)).doesNotContain("482913");
        assertThat(hash).hasSize(32); // HMAC-SHA256
    }

    @Test
    void matches_isTrueOnlyForTheRightCode() {
        KeyedHash hasher = new KeyedHash(FAKE_KEY);
        byte[] stored = hasher.hash("482913");

        assertThat(hasher.matches("482913", stored)).isTrue();
        assertThat(hasher.matches("482914", stored)).isFalse();
        assertThat(hasher.matches("", stored)).isFalse();
    }

    @Test
    void constructor_refusesAShortKey() {
        byte[] shortKey = Arrays.copyOf(FAKE_KEY, 31);

        assertThatThrownBy(() -> new KeyedHash(shortKey))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining("fake-code-key");
    }

    @Test
    void constructor_copiesTheKey_soChangingTheArrayLaterChangesNothing() {
        byte[] key = FAKE_KEY.clone();
        KeyedHash hasher = new KeyedHash(key);
        byte[] before = hasher.hash("482913");

        Arrays.fill(key, (byte) 0);

        assertThat(hasher.hash("482913")).isEqualTo(before);
    }

    @Test
    void toString_neverShowsTheKey() {
        assertThat(new KeyedHash(FAKE_KEY).toString()).doesNotContain("fake-code-key").contains("hidden");
    }
}
