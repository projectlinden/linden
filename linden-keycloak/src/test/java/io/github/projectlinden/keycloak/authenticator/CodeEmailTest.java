package io.github.projectlinden.keycloak.authenticator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.email.EmailException;
import org.keycloak.email.EmailTemplateProvider;
import org.keycloak.models.KeycloakContext;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.RealmProvider;
import org.keycloak.models.UserModel;
import org.keycloak.models.UserProvider;

class CodeEmailTest {

    private static final String REALM_ID = "fake-realm-000";
    private static final String TYPED_ADDRESS = "Fake-Person-000@example.org";

    private final KeycloakSession session = mock(KeycloakSession.class);
    private final RealmProvider realms = mock(RealmProvider.class);
    private final UserProvider users = mock(UserProvider.class);
    private final KeycloakContext context = mock(KeycloakContext.class);
    private final EmailTemplateProvider emails = mock(EmailTemplateProvider.class);
    private final RealmModel realm = mock(RealmModel.class);
    private final UserModel user = mock(UserModel.class);

    @BeforeEach
    void keycloakWithOneRealmAndOneUser() {
        when(session.realms()).thenReturn(realms);
        when(session.users()).thenReturn(users);
        when(session.getContext()).thenReturn(context);
        when(session.getProvider(EmailTemplateProvider.class)).thenReturn(emails);
        when(realms.getRealm(REALM_ID)).thenReturn(realm);
        when(users.getUserByEmail(realm, TYPED_ADDRESS)).thenReturn(user);
        when(user.isEnabled()).thenReturn(true);
        when(emails.setRealm(realm)).thenReturn(emails);
        when(emails.setUser(user)).thenReturn(emails);
    }

    @Test
    void spaced_putsASpaceInTheMiddle() {
        // "482 913" is easier to read and to type than "482913".
        assertThat(CodeEmail.spaced("482913")).isEqualTo("482 913");
        assertThat(CodeEmail.spaced("000123")).isEqualTo("000 123");
    }

    @Test
    void sendIn_sendsTheSpacedCode_inTheSubjectAndTheBody() throws EmailException {
        CodeEmail.sendIn(session, REALM_ID, TYPED_ADDRESS, "482 913");

        verify(emails).send("emailCodeSubject", List.of("482 913"), "email-code.ftl", Map.of("code", "482 913"));
    }

    @Test
    void sendIn_setsTheRealm_soThemeAndTextsAreOurs() throws EmailException {
        CodeEmail.sendIn(session, REALM_ID, TYPED_ADDRESS, "482 913");

        verify(context).setRealm(realm);
    }

    @Test
    void sendIn_anAddressWithoutAnAccount_sendsNothing() throws EmailException {
        when(users.getUserByEmail(realm, TYPED_ADDRESS)).thenReturn(null);

        CodeEmail.sendIn(session, REALM_ID, TYPED_ADDRESS, "482 913");

        verify(emails, never()).send(anyString(), anyList(), anyString(), anyMap());
    }

    @Test
    void sendIn_aDisabledAccount_sendsNothing() throws EmailException {
        when(user.isEnabled()).thenReturn(false);

        CodeEmail.sendIn(session, REALM_ID, TYPED_ADDRESS, "482 913");

        verify(emails, never()).send(anyString(), anyList(), anyString(), anyMap());
    }

    @Test
    void sendIn_aRealmGoneMeanwhile_sendsNothing() throws EmailException {
        when(realms.getRealm(REALM_ID)).thenReturn(null);

        CodeEmail.sendIn(session, REALM_ID, TYPED_ADDRESS, "482 913");

        verify(emails, never()).send(anyString(), anyList(), anyString(), anyMap());
    }

    @Test
    void sendIn_aFailedSend_neverCarriesTheAddressOrTheCode() throws EmailException {
        doThrow(new EmailException("550 no such user fake-person-000@example.org, code 482 913"))
                .when(emails).send(anyString(), any(), anyString(), any());

        assertThatThrownBy(() -> CodeEmail.sendIn(session, REALM_ID, TYPED_ADDRESS, "482 913"))
                .isInstanceOf(IllegalStateException.class)
                .hasNoCause()
                .message()
                .doesNotContain("@")
                .doesNotContain("482");
    }
}
