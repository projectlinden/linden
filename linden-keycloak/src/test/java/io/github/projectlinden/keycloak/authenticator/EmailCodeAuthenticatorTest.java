package io.github.projectlinden.keycloak.authenticator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.clearInvocations;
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
import java.time.Duration;
import java.time.Instant;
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
import org.keycloak.models.UserModel;
import org.keycloak.models.UserProvider;
import org.keycloak.sessions.AuthenticationSessionModel;

class EmailCodeAuthenticatorTest {

    private static final KeyedHash KEYED_HASH =
            new KeyedHash("fake-code-key-000-000-000-000-00".getBytes(StandardCharsets.UTF_8));
    private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");
    private static final String FIRST_CODE = "482913";
    private static final String SECOND_CODE = "135790";
    private static final String ADDRESS = "erik@example.com";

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
    private final CodeGenerator codeGenerator = mock(CodeGenerator.class);
    private final Clock clock = mock(Clock.class);
    private final RealmModel realm = mock(RealmModel.class);
    private final UserProvider users = mock(UserProvider.class);
    private final UserModel erik = mock(UserModel.class);

    private final EmailCodeAuthenticator authenticator =
            new EmailCodeAuthenticator(KEYED_HASH, codeGenerator, sameAnswerTime, clock);

    @BeforeEach
    void aLoginWindow() {
        HttpRequest request = mock(HttpRequest.class);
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
        when(codeGenerator.newCode()).thenReturn(FIRST_CODE, SECOND_CODE);
        when(clock.instant()).thenReturn(NOW);
        when(session.users()).thenReturn(users);
        when(users.getUserByEmail(realm, ADDRESS)).thenReturn(erik);
        when(erik.isEnabled()).thenReturn(true);
    }

    @Test
    void authenticate_showsTheAddressStep() {
        authenticator.authenticate(context);

        verify(page).setAttribute("step", "address");
        verify(page).createForm("email-code.ftl");
    }

    @Test
    void authenticate_withAnAddressHint_fillsItIn() {
        // The join flow: the person typed this address on the app's screen seconds ago.
        when(authSession.getClientNote("login_hint")).thenReturn(" Anna@Example.com ");

        authenticator.authenticate(context);

        verify(page).setAttribute("step", "address");
        verify(page).setAttribute("typedAddress", "Anna@Example.com");
    }

    @Test
    void authenticate_withAnAddressHint_neverSendsACodeByItself() {
        // A crafted link with login_hint must not make the server email anyone.
        when(authSession.getClientNote("login_hint")).thenReturn("anna@example.com");

        authenticator.authenticate(context);

        verify(sameAnswerTime, never()).run(any());
        verify(codeGenerator, never()).newCode();
        assertThat(sharedStore).isEmpty();
        assertThat(windowNotes).isEmpty();
    }

    @Test
    void authenticate_withAHintThatIsNoAddress_leavesTheFieldEmpty() {
        for (String hint : new String[] {"not-an-address", "a@b@c.dk", "   ", "a".repeat(300) + "@example.com"}) {
            when(authSession.getClientNote("login_hint")).thenReturn(hint);

            authenticator.authenticate(context);
        }

        verify(page, never()).setAttribute(eq("typedAddress"), any());
    }

    @Test
    void send_aTooLongAddress_isRefused_andNotShownBack_butAShortWrongOneIs() {
        post("send", "a".repeat(300) + "@example.com");
        verify(page, never()).setAttribute(eq("typedAddress"), any());

        post("send", "no-at-sign");
        verify(page).setAttribute("typedAddress", "no-at-sign");
        verify(page, times(2)).setError("emailCodeAddressInvalid");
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
    void check_theRightCode_logsIn_marksTheEmailVerified_andForgetsTheCode() {
        post("send", ADDRESS);

        postCode(FIRST_CODE);

        verify(context).setUser(erik);
        verify(erik).setEmailVerified(true);
        verify(context).success();
        assertThat(windowNotes).isEmpty();
    }

    @Test
    void check_theRightCodeWithASpace_logsIn() {
        post("send", ADDRESS);

        postCode("482 913");

        verify(context).success();
    }

    @Test
    void check_aWrongCode_showsTheCodeStepAgain_andCountsOneTry() {
        post("send", ADDRESS);
        clearInvocations(page);

        postCode("111111");

        verify(page).setError("emailCodeWrong");
        verify(page).setAttribute("step", "code");
        verify(page).setAttribute("typedAddress", ADDRESS);
        assertThat(new IssuedCodeNotes(authSession).load().orElseThrow().wrongTries()).isEqualTo(1);
        verify(context, never()).success();
    }

    @Test
    void check_theFifthWrongCode_usesTheCodeUp_andEvenTheRightOneIsRefusedAfterwards() {
        post("send", ADDRESS);
        for (int i = 0; i < 5; i++) {
            postCode("111111");
        }

        postCode(FIRST_CODE);

        verify(page, times(2)).setError("emailCodeUsedUp");
        verify(context, never()).success();
    }

    @Test
    void check_afterTenMinutes_isExpired() {
        post("send", ADDRESS);
        when(clock.instant()).thenReturn(NOW.plus(Duration.ofMinutes(10)));

        postCode(FIRST_CODE);

        verify(page).setError("emailCodeExpired");
        verify(context, never()).success();
    }

    @Test
    void check_theRightCode_forAnAddressWithoutAnAccount_looksLikeAWrongCode_andCounts() {
        // Only possible by guessing – the code was never sent. It must look and count like any wrong code.
        when(users.getUserByEmail(realm, ADDRESS)).thenReturn(null);
        post("send", ADDRESS);

        postCode(FIRST_CODE);

        verify(page).setError("emailCodeWrong");
        verify(context, never()).setUser(any());
        verify(context, never()).success();
        assertThat(new IssuedCodeNotes(authSession).load().orElseThrow().wrongTries()).isEqualTo(1);
    }

    @Test
    void check_theRightCode_forADisabledAccount_looksLikeAWrongCode() {
        when(erik.isEnabled()).thenReturn(false);
        post("send", ADDRESS);

        postCode(FIRST_CODE);

        verify(page).setError("emailCodeWrong");
        verify(context, never()).success();
    }

    @Test
    void check_withoutASentCode_showsTheAddressStep() {
        postCode(FIRST_CODE);

        verify(page).setAttribute("step", "address");
        verify(context, never()).success();
    }

    @Test
    void check_neverReportsToKeycloaksBruteForceDetection() {
        // Its lockout exists only for real accounts – its message would reveal them (rule E).
        post("send", ADDRESS);
        for (int i = 0; i < 6; i++) {
            postCode("111111");
        }

        verify(context, never()).failureChallenge(any(), any());
        verify(context, never()).failure(any());
        verify(context, never()).failure(any(), any());
    }

    @Test
    void resend_sendsANewCode_andTheOldOneStopsWorking() {
        post("send", ADDRESS);

        post("resend", null);
        postCode(FIRST_CODE);
        verify(page).setError("emailCodeWrong");

        postCode(SECOND_CODE);
        verify(context).success();
    }

    @Test
    void resend_countsLikeAnySend() {
        post("send", ADDRESS);
        post("resend", null);
        post("resend", null);

        post("resend", null);

        verify(page).setError("emailCodeLimit");
        verify(sameAnswerTime, times(4)).run(any());
    }

    @Test
    void resend_withoutAnAddress_showsTheAddressStep() {
        post("resend", null);

        verify(page).setAttribute("step", "address");
        verify(sameAnswerTime, never()).run(any());
    }

    @Test
    void change_forgetsTheCode_andShowsTheAddressStepWithTheAddressFilledIn() {
        // "Not right? Change it" – the typo is fixed in place, not typed again (UX-001 item 3, UX-003).
        post("send", ADDRESS);
        clearInvocations(page);

        post("change", null);

        assertThat(new IssuedCodeNotes(authSession).load()).isEmpty();
        verify(page).setAttribute("step", "address");
        verify(page).setAttribute("typedAddress", ADDRESS);
    }

    @Test
    void codePage_saysWhenTheCodeNoLongerWorks_soSendANewCodeShowsAtOnce() {
        post("send", ADDRESS);
        verify(page).setAttribute("codeNoLongerWorks", false);

        when(clock.instant()).thenReturn(NOW.plus(Duration.ofMinutes(10)));
        postCode(FIRST_CODE);

        verify(page).setAttribute("codeNoLongerWorks", true);
    }

    @Test
    void codePage_aWrongCode_stillWorks_soSendANewCodeWaits() {
        post("send", ADDRESS);
        clearInvocations(page);

        postCode("111111");

        verify(page).setAttribute("codeNoLongerWorks", false);
        verify(page, never()).setAttribute("codeNoLongerWorks", true);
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
                .containsAll(Arrays.asList(
                        EmailCodeAuthenticator.ADDRESS_INVALID,
                        EmailCodeAuthenticator.LIMIT_REACHED,
                        EmailCodeAuthenticator.CODE_WRONG,
                        EmailCodeAuthenticator.CODE_USED_UP,
                        EmailCodeAuthenticator.CODE_EXPIRED));
    }

    private void post(String action, String address) {
        postedForm.clear();
        postedForm.add("action", action);
        if (address != null) {
            postedForm.add("address", address);
        }
        authenticator.action(context);
    }

    private void postCode(String code) {
        postedForm.clear();
        postedForm.add("action", "check");
        postedForm.add("code", code);
        authenticator.action(context);
    }
}
