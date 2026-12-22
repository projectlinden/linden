package io.github.projectlinden.keycloak.authenticator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.projectlinden.keycloak.code.CodeCheck;
import io.github.projectlinden.keycloak.code.IssuedCode;
import io.github.projectlinden.keycloak.code.KeyedHash;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.keycloak.sessions.AuthenticationSessionModel;

class IssuedCodeNotesTest {

    private static final KeyedHash KEYED_HASH =
            new KeyedHash("fake-code-key-000-000-000-000-00".getBytes(StandardCharsets.UTF_8));
    private static final Instant SENT_AT = Instant.parse("2026-12-22T10:00:00.123Z");
    private static final String CODE = "482913";

    private final Map<String, String> savedNotes = new HashMap<>();
    private final IssuedCodeNotes notes = new IssuedCodeNotes(authSessionKeepingNotesIn(savedNotes));

    @Test
    void save_thenLoad_givesTheSameCodeBack() {
        IssuedCode sent = IssuedCode.issue(KEYED_HASH.hash(CODE), SENT_AT);

        notes.save(sent);
        IssuedCode loaded = notes.load().orElseThrow();

        assertThat(loaded.expiresAt()).isEqualTo(sent.expiresAt());
        assertThat(loaded.wrongTries()).isZero();
        assertThat(loaded.check(CODE, KEYED_HASH, SENT_AT).result()).isEqualTo(CodeCheck.Result.CORRECT);
    }

    @Test
    void save_keepsTheWrongTries() {
        IssuedCode afterAWrongTry = IssuedCode.issue(KEYED_HASH.hash(CODE), SENT_AT)
                .check("111111", KEYED_HASH, SENT_AT)
                .code();

        notes.save(afterAWrongTry);

        assertThat(notes.load().orElseThrow().wrongTries()).isEqualTo(1);
    }

    @Test
    void save_neverKeepsTheCodeItself() {
        notes.save(IssuedCode.issue(KEYED_HASH.hash(CODE), SENT_AT));

        assertThat(savedNotes.values()).noneMatch(value -> value.contains(CODE));
    }

    @Test
    void load_nothingSaved_isEmpty() {
        assertThat(notes.load()).isEmpty();
    }

    @Test
    void load_aBrokenNote_isEmpty_neverAnError() {
        notes.save(IssuedCode.issue(KEYED_HASH.hash(CODE), SENT_AT));

        savedNotes.put(IssuedCodeNotes.HASH, "not base64 !!");
        assertThat(notes.load()).isEmpty();

        notes.save(IssuedCode.issue(KEYED_HASH.hash(CODE), SENT_AT));
        savedNotes.put(IssuedCodeNotes.EXPIRES_AT, "not-a-time");
        assertThat(notes.load()).isEmpty();

        notes.save(IssuedCode.issue(KEYED_HASH.hash(CODE), SENT_AT));
        savedNotes.put(IssuedCodeNotes.WRONG_TRIES, "many");
        assertThat(notes.load()).isEmpty();
    }

    @Test
    void load_aMissingNote_isEmpty() {
        notes.save(IssuedCode.issue(KEYED_HASH.hash(CODE), SENT_AT));

        savedNotes.remove(IssuedCodeNotes.WRONG_TRIES);

        assertThat(notes.load()).isEmpty();
    }

    @Test
    void typedAddress_isKeptExactlyAsTyped() {
        // The page shows it back as typed – never Keycloak's stored version (rule E).
        notes.saveTypedAddress("Erik@Example.com");

        assertThat(notes.typedAddress()).contains("Erik@Example.com");
    }

    @Test
    void clear_forgetsTheCodeAndTheAddress() {
        notes.save(IssuedCode.issue(KEYED_HASH.hash(CODE), SENT_AT));
        notes.saveTypedAddress("erik@example.com");

        notes.clear();

        assertThat(notes.load()).isEmpty();
        assertThat(notes.typedAddress()).isEmpty();
        assertThat(savedNotes).isEmpty();
    }

    /** A stand-in for Keycloak's login-window session that keeps its notes in a plain map. */
    private static AuthenticationSessionModel authSessionKeepingNotesIn(Map<String, String> notes) {
        AuthenticationSessionModel authSession = mock(AuthenticationSessionModel.class);
        doAnswer(call -> notes.put(call.getArgument(0), call.getArgument(1)))
                .when(authSession).setAuthNote(anyString(), anyString());
        doAnswer(call -> notes.remove(call.<String>getArgument(0)))
                .when(authSession).removeAuthNote(anyString());
        when(authSession.getAuthNote(anyString())).thenAnswer(call -> notes.get(call.<String>getArgument(0)));
        return authSession;
    }
}
