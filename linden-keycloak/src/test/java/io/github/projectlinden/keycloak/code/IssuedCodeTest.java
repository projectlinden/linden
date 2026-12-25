package io.github.projectlinden.keycloak.code;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class IssuedCodeTest {

    private static final KeyedHash HASHER =
            new KeyedHash("fake-code-key-000-000-000-000-00".getBytes(StandardCharsets.UTF_8));
    private static final Instant SENT_AT = Instant.parse("2026-12-22T10:00:00Z");
    private static final String CODE = "482913";

    private static IssuedCode freshCode() {
        return IssuedCode.issue(HASHER.hash(CODE), SENT_AT);
    }

    @Test
    void check_theRightCode_isCorrect() {
        CodeCheck check = freshCode().check(CODE, HASHER, SENT_AT.plusSeconds(30));

        assertThat(check.result()).isEqualTo(CodeCheck.Result.CORRECT);
    }

    @Test
    void check_theRightCodeWithSpaces_isCorrect() {
        // The email's subject shows "482 913" – people copy it like that.
        IssuedCode code = freshCode();

        assertThat(code.check("482 913", HASHER, SENT_AT).result()).isEqualTo(CodeCheck.Result.CORRECT);
        assertThat(code.check(" 482913 ", HASHER, SENT_AT).result()).isEqualTo(CodeCheck.Result.CORRECT);
        assertThat(code.check("482\u00A0913", HASHER, SENT_AT).result()).isEqualTo(CodeCheck.Result.CORRECT);
    }

    @Test
    void check_aWrongCode_countsOneTry() {
        CodeCheck check = freshCode().check("111111", HASHER, SENT_AT);

        assertThat(check.result()).isEqualTo(CodeCheck.Result.WRONG);
        assertThat(check.code().wrongTries()).isEqualTo(1);
    }

    @Test
    void check_theFifthWrongTry_usesTheCodeUp() {
        IssuedCode code = freshCode();
        for (int i = 0; i < 4; i++) {
            code = code.check("111111", HASHER, SENT_AT).code();
        }

        CodeCheck fifth = code.check("111111", HASHER, SENT_AT);

        assertThat(fifth.result()).isEqualTo(CodeCheck.Result.USED_UP);
        assertThat(fifth.code().wrongTries()).isEqualTo(5);
    }

    @Test
    void check_onceUsedUp_evenTheRightCodeIsRefused() {
        IssuedCode code = freshCode();
        for (int i = 0; i < 5; i++) {
            code = code.check("111111", HASHER, SENT_AT).code();
        }

        assertThat(code.check(CODE, HASHER, SENT_AT).result()).isEqualTo(CodeCheck.Result.USED_UP);
    }

    @Test
    void check_atTheMomentItExpires_isExpired() {
        IssuedCode code = freshCode();

        assertThat(code.check(CODE, HASHER, code.expiresAt().minusMillis(1)).result())
                .isEqualTo(CodeCheck.Result.CORRECT);
        assertThat(code.check(CODE, HASHER, code.expiresAt()).result()).isEqualTo(CodeCheck.Result.EXPIRED);
    }
}
