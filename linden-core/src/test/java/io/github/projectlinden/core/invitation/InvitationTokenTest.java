package io.github.projectlinden.core.invitation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InvitationTokenTest {

    private static final String FIXED = "A".repeat(43);

    @Test
    void generate_returns43UrlSafeCharacters() {
        assertThat(InvitationToken.generate().value()).matches("[A-Za-z0-9_-]{43}");
    }

    @Test
    void generate_neverRepeatsItself() {
        Set<String> values = new HashSet<>();
        for (int i = 0; i < 1_000; i++) {
            values.add(InvitationToken.generate().value());
        }
        assertThat(values).hasSize(1_000);
    }

    @Test
    void fingerprint_is32Bytes() {
        assertThat(InvitationToken.generate().fingerprint()).hasSize(32);
    }

    @Test
    void fingerprint_isTheKnownSha256OfTheTokenText() {
        // Pinned on purpose: if this changes, every stored invitation stops working.
        byte[] expected = HexFormat.of()
                .parseHex("0f007385b6f9d4b7eeb2748605afe1a984a0a3bfa3f014d09e2a784ce9e5cd1a");

        assertThat(new InvitationToken(FIXED).fingerprint()).isEqualTo(expected);
    }

    @Test
    void fingerprint_isStableAndDiffersBetweenTokens() {
        InvitationToken token = InvitationToken.generate();

        assertThat(token.fingerprint()).isEqualTo(token.fingerprint());
        assertThat(token.fingerprint()).isNotEqualTo(InvitationToken.generate().fingerprint());
    }

    @Test
    void toString_neverShowsTheValue() {
        InvitationToken token = InvitationToken.generate();

        assertThat(token.toString()).doesNotContain(token.value());
        assertThat("logged: %s".formatted(token)).doesNotContain(token.value());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",   // 42 characters
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA", // 44 characters
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA+",  // classic Base64, not URL-safe
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA/",
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",  // padding
            "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA "
    })
    void constructor_rejectsTheWrongFormat_withoutEchoingTheValue(String value) {
        assertThatThrownBy(() -> new InvitationToken(value))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invitation token has the wrong format");
    }
}
