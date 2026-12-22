package io.github.projectlinden.keycloak.authenticator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.projectlinden.keycloak.code.CodeGenerator;
import io.github.projectlinden.keycloak.code.KeyedHash;
import io.github.projectlinden.keycloak.timing.SameAnswerTime;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.MultivaluedMap;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.forms.login.LoginFormsProvider;
import org.keycloak.http.HttpRequest;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.models.RealmModel;
import org.keycloak.models.SingleUseObjectProvider;
import org.keycloak.sessions.AuthenticationSessionModel;

class EmailCodeAuthenticatorTest {

    private static final KeyedHash KEYED_HASH =
            new KeyedHash("fake-code-key-000-000-000-000-00".getBytes(StandardCharsets.UTF_8));
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-22T10:00:00Z"), ZoneOffset.UTC);

    private final Map<String, String> windowNotes = new HashMap<>();
    private final Map<String, Map<String, String>> sharedStore = new HashMap<>();
    private final MultivaluedMap<String, String> postedForm = new MultivaluedHashMap<>();

    // Built before any stubbing starts: Mockito refuses a mock being made inside another mock's when(…).
    private final AuthenticationSessionModel authSession = KeycloakFakes.authSessionKeepingNotesIn(windowNotes);
    private final SingleUseObjectProvider sharedStoreFake = KeycloakFakes.singleUseObjectsKeepingEntriesIn(sharedStore);
    private final KeycloakSessionFactory sessionFactory = mock(KeycloakSessionFactory.class);

    private final AuthenticationFlowContext context = mock(AuthenticationFlowContext.class);
    private final KeycloakSession session = mock(KeycloakSession.class);
    private final LoginFormsProvider page = mock(LoginFormsProvider.class, RETURNS_SELF);
    private final SameAnswerTime sameAnswerTime = mock(SameAnswerTime.class);

    private final EmailCodeAuthenticator authenticator =
            new EmailCodeAuthenticator(KEYED_HASH, new CodeGenerator(), sameAnswerTime, CLOCK);

    @BeforeEach
    void aLoginWindow() {
        HttpRequest request = mock(HttpRequest.class);
        RealmModel realm = mock(RealmModel.class);
        when(context.getHttpRequest()).thenReturn(request);
        when(request.getDecodedFormParameters()).thenReturn(postedForm);
        when(context.getAuthenticationSession()).thenReturn(authSession);
        when(context.getSession()).thenReturn(session);
        when(context.getRealm()).thenReturn(realm);
        when(context.form()).thenReturn(page);
        when(realm.getId()).thenReturn("fake-realm-000");
        when(session.singleUseObjects()).thenReturn(sharedStoreFake);
        when(session.getKeycloakSessionFactory()).thenReturn(sessionFactory);
        when(sameAnswerTime.run(any())).thenReturn(SameAnswerTime.Outcome.DONE);
    }

    @Test
    void authenticate_showsTheAddressStep() {
        authenticator.authenticate(context);

        verify(page).setAttribute("step", "address");
        verify(page).createForm("email-code.ftl");
    }

    @Test
    void send_showsTheCodeStep_withTheAddressAsTyped() {
        post("send", "  Erik@Example.com ");

        verify(page).setAttribute("step", "code");
        verify(page).setAttribute("typedAddress", "Erik@Example.com");
        assertThat(new IssuedCodeNotes(authSession).load()).isPresent();
    }

    @Test
    void send_neverLooksUpTheAccount_inTheRequest() {
        // Known and unknown addresses must do the same work here – the lookup happens in CodeEmail's own session.
        post("send", "erik@example.com");

        verify(session, never()).users();
    }

    @Test
    void send_alwaysWaitsForTheSameAnswerTime() {
        post("send", "erik@example.com");

        verify(sameAnswerTime).run(any());
    }

    @Test
    void send_theFourthWithinAnHour_isRefused_afterTheSameAnswerTime() {
        for (int i = 0; i < 4; i++) {
            post("send", "erik@example.com");
        }

        verify(page).setError("emailCodeLimit");
        verify(page, times(3)).setAttribute("step", "code");
        verify(sameAnswerTime, times(4)).run(any());
    }

    @Test
    void send_countsPerAddress_howeverItIsTyped() {
        post("send", "erik@example.com");
        post("send", "ERIK@example.com");
        post("send", " Erik@Example.com");
        post("send", "erik@EXAMPLE.COM");

        verify(page).setError("emailCodeLimit");
    }

    @Test
    void send_aFailedEmail_stillShowsTheCodeStep() {
        when(sameAnswerTime.run(any())).thenReturn(SameAnswerTime.Outcome.FAILED);

        post("send", "erik@example.com");

        verify(page).setAttribute("step", "code");
    }

    @Test
    void send_somethingThatIsNotAnAddress_asksAgain_withoutCountingOrWaiting() {
        String tooLong = "a".repeat(250) + "@b.dk";
        for (String typed : new String[] {"", "   ", "no-at-sign", "a@b@c.dk", "@example.com", "erik@", "er ik@example.com", tooLong}) {
            post("send", typed);
        }
        postedForm.clear();
        postedForm.add("action", "send");
        authenticator.action(context);

        verify(page, times(9)).setError("emailCodeAddressInvalid");
        verify(sameAnswerTime, never()).run(any());
        assertThat(sharedStore).isEmpty();
    }

    @Test
    void send_aTooLongAddress_isNotShownBack() {
        post("send", "a".repeat(300) + "@example.com");

        verify(page, never()).setAttribute(eq("typedAddress"), any());
    }

    @Test
    void send_anotherAddress_forgetsTheEarlierCode() {
        post("send", "erik@example.com");

        post("send", "not an address");

        assertThat(new IssuedCodeNotes(authSession).load()).isEmpty();
    }

    @Test
    void action_withoutAKnownAction_showsTheAddressStep() {
        authenticator.action(context);

        verify(page).setAttribute("step", "address");
        verify(sameAnswerTime, never()).run(any());
    }

    @Test
    void requiresUser_isFalse_theAddressIsAskedHere() {
        assertThat(authenticator.requiresUser()).isFalse();
    }

    @Test
    void everyErrorTheAuthenticatorShows_hasAnEnglishText() throws IOException {
        Properties messages = new Properties();
        try (InputStream in = getClass().getClassLoader()
                        .getResourceAsStream("theme/linden/login/messages/messages_en.properties");
                Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            messages.load(reader);
        }

        assertThat(messages.stringPropertyNames())
                .containsAll(Arrays.asList(EmailCodeAuthenticator.ADDRESS_INVALID, EmailCodeAuthenticator.LIMIT_REACHED));
    }

    private void post(String action, String address) {
        postedForm.clear();
        postedForm.add("action", action);
        postedForm.add("address", address);
        authenticator.action(context);
    }
}
