package io.github.projectlinden.core.account;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * An email address is personal data: checked once at the border, compared the way Keycloak compares it, and never
 * written into a log line or an error message.
 */
class EmailAddressTest {

    @Test
    void anAddress_isTrimmedAndLowerCased() {
        assertThat(new EmailAddress("  Tester@Example.COM ").value()).isEqualTo("tester@example.com");
    }

    @Test
    void nordicLetters_areKept() {
        assertThat(new EmailAddress("ØYVIND@example.com").value()).isEqualTo("øyvind@example.com");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "   ",
            "no-at-sign.example.com",
            "@example.com",
            "tester@",
            "two@at@example.com",
            "with space@example.com",
            "tester@exa\tmple.com",
            "tester@example.com\nBcc: other@example.com"
    })
    void aMalformedAddress_isRefused(String malformed) {
        assertThatThrownBy(() -> new EmailAddress(malformed)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aTooLongAddress_isRefused() {
        String tooLong = "a".repeat(243) + "@example.com"; // 255 characters

        assertThatThrownBy(() -> new EmailAddress(tooLong)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theLongestAllowedAddress_isAccepted() {
        String longest = "a".repeat(242) + "@example.com"; // 254 characters

        assertThat(new EmailAddress(longest).value()).hasSize(254);
    }

    @Test
    void toString_neverShowsTheAddress() {
        assertThat(new EmailAddress("tester@example.com").toString())
                .doesNotContain("tester")
                .doesNotContain("example");
    }

    @Test
    void theRefusal_neverCarriesTheAddress() {
        assertThatThrownBy(() -> new EmailAddress("secret-person example.com"))
                .hasMessageNotContaining("secret-person");
    }

    @Test
    void theExceptions_neverCarryAnAddress() {
        // A control that the check can see an address at all: the record's value holds it.
        assertThat(new EmailAddress("tester@example.com").value()).contains("tester");

        assertThat(new AccountAlreadyExistsException().getMessage()).doesNotContain("@");
        assertThat(new AccountProvisioningUnavailableException(new RuntimeException("cause")).getMessage())
                .doesNotContain("@");
    }
}
