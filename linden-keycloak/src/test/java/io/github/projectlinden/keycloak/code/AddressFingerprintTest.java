package io.github.projectlinden.keycloak.code;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class AddressFingerprintTest {

    private static final KeyedHash KEYED_HASH =
            new KeyedHash("fake-code-key-000-000-000-000-00".getBytes(StandardCharsets.UTF_8));

    @Test
    void of_isTheSameForTheSameAddress_typedDifferently() {
        // One person, one counter – however the address was typed.
        String fingerprint = AddressFingerprint.of("erik@example.com", KEYED_HASH);

        assertThat(AddressFingerprint.of("Erik@Example.com", KEYED_HASH)).isEqualTo(fingerprint);
        assertThat(AddressFingerprint.of("  erik@example.com ", KEYED_HASH)).isEqualTo(fingerprint);
    }

    @Test
    void of_differsForAnotherAddress() {
        assertThat(AddressFingerprint.of("erik@example.com", KEYED_HASH))
                .isNotEqualTo(AddressFingerprint.of("anna@example.com", KEYED_HASH));
    }

    @Test
    void of_neverContainsTheAddress() {
        String fingerprint = AddressFingerprint.of("erik@example.com", KEYED_HASH);

        assertThat(fingerprint).doesNotContain("erik").doesNotContain("example").doesNotContain("@");
    }

    @Test
    void of_isSafeToUseAsAStorageKey() {
        // URL-safe Base64 without padding: only letters, digits, - and _.
        assertThat(AddressFingerprint.of("erik@example.com", KEYED_HASH)).matches("[A-Za-z0-9_-]+");
    }

    @Test
    void of_isNotTheSameAsTheCodesFingerprint() {
        // A code and an address never share a fingerprint, even if someone typed six digits as the address.
        String typed = "482913";

        assertThat(AddressFingerprint.of(typed, KEYED_HASH))
                .isNotEqualTo(java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(KEYED_HASH.hash(typed)));
    }
}
