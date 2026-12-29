package io.github.projectlinden.keycloak.authenticator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.email.EmailException;
import org.keycloak.email.EmailSenderProvider;
import org.keycloak.models.KeycloakContext;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.RealmProvider;
import org.keycloak.models.ThemeManager;
import org.keycloak.models.UserModel;
import org.keycloak.models.UserProvider;
import org.keycloak.theme.Theme;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

class CodeEmailTest {

    private static final String REALM_ID = "fake-realm-000";
    private static final String TYPED_ADDRESS = "Fake-Person-000@example.org";

    private final KeycloakSession session = mock(KeycloakSession.class);
    private final RealmProvider realms = mock(RealmProvider.class);
    private final UserProvider users = mock(UserProvider.class);
    private final KeycloakContext context = mock(KeycloakContext.class);
    private final ThemeManager themes = mock(ThemeManager.class);
    private final Theme emailTheme = mock(Theme.class);
    private final EmailSenderProvider emails = mock(EmailSenderProvider.class);
    private final RealmModel realm = mock(RealmModel.class);
    private final UserModel user = mock(UserModel.class);

    @BeforeEach
    void keycloakWithOneRealmAndOneUser() throws IOException {
        when(session.realms()).thenReturn(realms);
        when(session.users()).thenReturn(users);
        when(session.getContext()).thenReturn(context);
        when(session.theme()).thenReturn(themes);
        when(themes.getTheme(Theme.Type.EMAIL)).thenReturn(emailTheme);
        when(emailTheme.getEnhancedMessages(realm, Locale.ENGLISH)).thenReturn(fakeTexts());
        when(session.getProvider(EmailSenderProvider.class)).thenReturn(emails);
        when(realms.getRealm(REALM_ID)).thenReturn(realm);
        when(realm.getSmtpConfig()).thenReturn(Map.of());
        when(users.getUserByEmail(realm, TYPED_ADDRESS)).thenReturn(user);
        when(user.isEnabled()).thenReturn(true);
    }

    @Test
    void sendIn_sendsPlainTextOnly_neverAnHtmlPart() throws EmailException {
        // SEC-021, UX-003: no HTML part – that is where links, buttons and tracking pictures would live.
        CodeEmail.sendIn(session, REALM_ID, TYPED_ADDRESS, "482 913");

        verify(emails).send(anyMap(), eq(user), startsWith("482 913"), anyString(), isNull());
    }

    @Test
    void sendIn_anAddressWithoutAnAccount_sendsNothing() throws EmailException {
        when(users.getUserByEmail(realm, TYPED_ADDRESS)).thenReturn(null);

        CodeEmail.sendIn(session, REALM_ID, TYPED_ADDRESS, "482 913");

        verify(emails, never()).send(anyMap(), any(UserModel.class), anyString(), anyString(), any());
    }

    @Test
    void sendIn_aDisabledAccount_sendsNothing() throws EmailException {
        when(user.isEnabled()).thenReturn(false);

        CodeEmail.sendIn(session, REALM_ID, TYPED_ADDRESS, "482 913");

        verify(emails, never()).send(anyMap(), any(UserModel.class), anyString(), anyString(), any());
    }

    @Test
    void sendIn_aFailedSend_neverCarriesTheAddressOrTheCode() throws EmailException {
        doThrow(new EmailException("550 no such user fake-person-000@example.org, code 482 913"))
                .when(emails).send(anyMap(), any(UserModel.class), anyString(), anyString(), any());

        // The message is built from types and code lines only – so it is safe to log as it is.
        assertThatThrownBy(() -> CodeEmail.sendIn(session, REALM_ID, TYPED_ADDRESS, "482 913"))
                .isInstanceOf(CodeEmail.CodeEmailFailure.class)
                .hasNoCause()
                .message()
                .contains("EmailException")
                .contains(" – at ")
                .doesNotContain("@")
                .doesNotContain("482");
    }

    @Test
    void causeTypes_namesEveryKindOfFailure_neverItsText() {
        Exception failure = new IllegalStateException(
                "fake outer for fake-person-000@example.org",
                new EmailException("550 no such user fake-person-000@example.org", new RuntimeException("482 913")));

        String types = CodeEmail.causeTypes(failure);

        assertThat(types).isEqualTo("IllegalStateException <- EmailException <- RuntimeException");
    }

    @Test
    void whereItFailed_namesTheCodeLines_neverTheText() {
        Exception failure = new IllegalStateException(
                "fake outer", new IllegalArgumentException("fake-person-000@example.org 482 913"));

        String where = CodeEmail.whereItFailed(failure);

        assertThat(where)
                .contains("CodeEmailTest.whereItFailed_namesTheCodeLines_neverTheText")
                .doesNotContain("@")
                .doesNotContain("482");
    }

    @Test
    void causeTypes_stopsAfterTenCauses_evenForAnEndlessChain() {
        Exception endless = new IllegalStateException("fake");
        Exception middle = new IllegalArgumentException("fake", endless);
        endless.initCause(middle); // a loop: each is the other's cause

        String types = CodeEmail.causeTypes(endless);

        assertThat(types.split(" <- ")).hasSize(10);
    }

    private static Properties fakeTexts() {
        Properties texts = new Properties();
        for (String key : CodeEmailText.KEYS) {
            texts.setProperty(key, key.equals(CodeEmailText.SUBJECT) ? "{0} is your fake code" : "fake text " + key);
        }
        return texts;
    }
}
