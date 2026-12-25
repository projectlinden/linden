package io.github.projectlinden.keycloak.authenticator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.webauthn4j.util.exception.WebAuthnException;
import io.github.projectlinden.keycloak.code.CodeGenerator;
import io.github.projectlinden.keycloak.code.KeyedHash;
import io.github.projectlinden.keycloak.timing.SameAnswerTime;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.MultivaluedMap;
import jakarta.ws.rs.core.UriInfo;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.WebAuthnConstants;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.common.util.Base64Url;
import org.keycloak.events.EventBuilder;
import org.keycloak.forms.login.LoginFormsProvider;
import org.keycloak.http.HttpRequest;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.SubjectCredentialManager;
import org.keycloak.models.UserModel;
import org.keycloak.models.UserProvider;
import org.keycloak.models.WebAuthnPolicy;
import org.keycloak.sessions.AuthenticationSessionModel;

/**
 * The passkey comes first (ADR-0012 point 7). Keycloak's own passkey code checks the phone's answer; these tests guard
 * what our step adds around it: the page never names an account (rule E), every failure looks the same, and nothing
 * the browser sends besides the phone's answer is ever used to look someone up.
 */
class PasskeyOrCodeAuthenticatorPasskeyTest {

    private static final String ERIKS_ID = "fake-user-000";
    private static final String ADDRESS = "erik@example.com";

    private final Map<String, String> windowNotes = new HashMap<>();
    private final MultivaluedMap<String, String> postedForm = new MultivaluedHashMap<>();

    // Built before any stubbing starts: Mockito refuses a mock being made inside another mock's when(…).
    private final AuthenticationSessionModel authSession = KeycloakFakes.authSessionKeepingNotesIn(windowNotes);
    private final SubjectCredentialManager eriksPasskeys =
            mock(SubjectCredentialManager.class, withSettings().defaultAnswer(CALLS_REAL_METHODS));

    private final AuthenticationFlowContext context = mock(AuthenticationFlowContext.class);
    private final KeycloakSession session = mock(KeycloakSession.class);
    private final LoginFormsProvider page = mock(LoginFormsProvider.class, RETURNS_SELF);
    private final EventBuilder event = mock(EventBuilder.class, RETURNS_SELF);
    private final SameAnswerTime sameAnswerTime = mock(SameAnswerTime.class);
    private final CodeGenerator codeGenerator = mock(CodeGenerator.class);
    private final RealmModel realm = mock(RealmModel.class);
    private final UserProvider users = mock(UserProvider.class);
    private final UserModel erik = mock(UserModel.class);

    private final PasskeyOrCodeAuthenticator authenticator = new PasskeyOrCodeAuthenticator(
            new KeyedHash("fake-code-key-000-000-000-000-00".getBytes(StandardCharsets.UTF_8)),
            codeGenerator, sameAnswerTime, Clock.systemUTC());

    @BeforeEach
    void aLoginWindowWithoutAnAddress() {
        HttpRequest request = mock(HttpRequest.class);
        UriInfo uriInfo = mock(UriInfo.class);
        WebAuthnPolicy passkeyPolicy = new WebAuthnPolicy();
        passkeyPolicy.setRpId("kloen.nu");
        passkeyPolicy.setUserVerificationRequirement("required");

        when(context.getHttpRequest()).thenReturn(request);
        when(request.getDecodedFormParameters()).thenReturn(postedForm);
        when(context.getAuthenticationSession()).thenReturn(authSession);
        when(context.getSession()).thenReturn(session);
        when(context.getRealm()).thenReturn(realm);
        when(context.form()).thenReturn(page);
        when(context.getEvent()).thenReturn(event);
        when(context.getUriInfo()).thenReturn(uriInfo);
        when(uriInfo.getBaseUri()).thenReturn(URI.create("https://login.kloen.nu/"));
        when(realm.getWebAuthnPolicyPasswordless()).thenReturn(passkeyPolicy);
        when(session.users()).thenReturn(users);
        when(users.getUserById(realm, ERIKS_ID)).thenReturn(erik);
        when(erik.getId()).thenReturn(ERIKS_ID);
        when(erik.isEnabled()).thenReturn(true);
        when(erik.credentialManager()).thenReturn(eriksPasskeys);
    }

    // --- the first page ---------------------------------------------------------------------------------------------

    @Test
    void authenticate_withoutAnAddress_showsThePasskeyPage_namingNoAccount() {
        // Rule E: nobody has typed anything yet, so the page lists no passkeys – the phone offers whichever it holds.
        // Break check: set a user in PasskeyOrCodeAuthenticator before the passkey page is made → red.
        authenticator.authenticate(context);

        verify(page).setAttribute(WebAuthnConstants.IS_USER_IDENTIFIED, "false");
        verify(page, never()).setAttribute(eq(WebAuthnConstants.ALLOWED_AUTHENTICATORS), any());
        verify(page).createLoginWebAuthn();
        verify(page, never()).createForm(anyString());
        assertThat(windowNotes).containsKey(WebAuthnConstants.AUTH_CHALLENGE_NOTE);
    }

    @Test
    void authenticate_withSomeoneStillLoggedIn_startsFromNobody() {
        // prompt=login (SEC-007, SEC-018): Keycloak's cookie step sets the account still logged in in this browser.
        // The fresh login must not name it – and may be someone else on a shared tablet. Found by KeycloakLoginIT.
        // Break check: remove context.clearUser() from PasskeyOrCodeAuthenticator.authenticate → red.
        AtomicReference<UserModel> knownAccount = new AtomicReference<>(erik);
        when(context.getUser()).thenAnswer(call -> knownAccount.get());
        doAnswer(call -> {
            knownAccount.set(null);
            return null;
        }).when(context).clearUser();

        authenticator.authenticate(context);

        verify(context).clearUser();
        verify(page).setAttribute(WebAuthnConstants.IS_USER_IDENTIFIED, "false");
        verify(page, never()).setAttribute(eq(WebAuthnConstants.ALLOWED_AUTHENTICATORS), any());
    }

    @Test
    void authenticate_withAnAddressThatIsNoAddress_stillShowsThePasskeyPage() {
        for (String hint : new String[] {"not-an-address", "a@b@c.dk", "   "}) {
            when(authSession.getClientNote("login_hint")).thenReturn(hint);

            authenticator.authenticate(context);
        }

        verify(page, never()).setAttribute(eq("typedAddress"), any());
        verify(page, never()).createForm(anyString());
    }

    @Test
    void authenticate_withAnAddress_skipsThePasskey_andShowsTheAddressStep() {
        // Joining: a new person has no passkey yet – straight to the code, the address filled in.
        when(authSession.getClientNote("login_hint")).thenReturn(ADDRESS);

        authenticator.authenticate(context);

        verify(page).setAttribute("step", "address");
        verify(page).setAttribute("typedAddress", ADDRESS);
        verify(page, never()).createLoginWebAuthn();
        verify(context).clearUser(); // the code may log in someone other than who is still logged in here
        assertThat(windowNotes).doesNotContainKey(WebAuthnConstants.AUTH_CHALLENGE_NOTE);
    }

    // --- the phone's answer -----------------------------------------------------------------------------------------

    @Test
    void passkey_aGoodAnswer_logsIn() {
        authenticator.authenticate(context);
        doReturn(true).when(eriksPasskeys).isValid(anyList());

        postPhoneAnswer();

        verify(context).setUser(erik);
        verify(context).success("webauthn-passwordless");
    }

    @Test
    void passkey_aFakeSignature_isRefused_andNobodyIsLoggedIn() {
        // Security chat, condition c: a wrong signature must never log anyone in.
        authenticator.authenticate(context);
        doReturn(false).when(eriksPasskeys).isValid(anyList());

        postPhoneAnswer();

        assertNobodyLoggedIn();
        assertTheOneFailureText();
    }

    @Test
    void passkey_anAnswerKeycloakCannotRead_isRefusedTheSameWay() {
        authenticator.authenticate(context);
        doThrow(new WebAuthnException("fake broken answer")).when(eriksPasskeys).isValid(anyList());

        postPhoneAnswer();

        assertNobodyLoggedIn();
        assertTheOneFailureText();
    }

    @Test
    void passkey_forAnAccountThatIsGone_looksLikeAnyOtherFailure() {
        // Keycloak would say "not registered" – the page never tells a deleted account from a bad answer (rule E).
        authenticator.authenticate(context);
        when(users.getUserById(realm, ERIKS_ID)).thenReturn(null);

        postPhoneAnswer();

        assertNobodyLoggedIn();
        assertTheOneFailureText();
    }

    @Test
    void passkey_withoutAnAccountFromThePhone_isRefused() {
        // Our passkeys are discoverable: a real answer always says whose it is.
        authenticator.authenticate(context);
        fillInPhoneAnswer();
        postedForm.remove(WebAuthnConstants.USER_HANDLE);

        authenticator.action(context);

        assertNobodyLoggedIn();
        verify(page).setError(PasskeyStep.FAILED);
    }

    @Test
    void passkey_aTypedUsername_isNeverLookedUp() {
        // Keycloak's passkey step would look up a typed username and say whether it exists (rule E). Ours never asks
        // for one, so one that arrives anyway is refused before any lookup.
        authenticator.authenticate(context);
        fillInPhoneAnswer();
        postedForm.add("username", ADDRESS);

        authenticator.action(context);

        verifyNoInteractions(users);
        assertNobodyLoggedIn();
        verify(page).setError(PasskeyStep.FAILED);
    }

    @Test
    void passkey_cancelledOnThePhone_showsThePageAgain_withoutAnError() {
        // UX-003 item 1: cancelling the phone's prompt is not a mistake.
        authenticator.authenticate(context);
        postedForm.clear();
        postedForm.add("action", "passkey");
        postedForm.add(WebAuthnConstants.ERROR, "NotAllowedError: fake – the person cancelled");

        authenticator.action(context);

        assertNobodyLoggedIn();
        verify(page, never()).setError(anyString());
        verify(page, never()).setError(anyString(), any());
        verify(page, times(2)).createLoginWebAuthn();
    }

    @Test
    void passkey_failures_neverReachKeycloaksLockout() {
        // Brute-force detection is off (realm file), and passkey failures never report to it either.
        authenticator.authenticate(context);
        doReturn(false).when(eriksPasskeys).isValid(anyList());

        postPhoneAnswer();

        verify(context, never()).failureChallenge(any(), any());
        verify(context, never()).failure(any());
        verify(context, never()).failure(any(), any());
    }

    // --- the ways off the passkey page ------------------------------------------------------------------------------

    @Test
    void code_forgetsThePasskeyChallenge_andShowsAnEmptyAddressStep() {
        authenticator.authenticate(context);
        postedForm.add("action", "code");

        authenticator.action(context);

        assertThat(windowNotes).doesNotContainKey(WebAuthnConstants.AUTH_CHALLENGE_NOTE);
        verify(page).setAttribute("step", "address");
        verify(page, never()).setAttribute(eq("typedAddress"), any());
        verify(sameAnswerTime, never()).run(any());
    }

    @Test
    void back_fromTheAddressStep_showsThePasskeyPageAgain_withoutAnError() {
        postedForm.add("action", "back");

        authenticator.action(context);

        verify(page).createLoginWebAuthn();
        verify(page).setAttribute(WebAuthnConstants.IS_USER_IDENTIFIED, "false");
        verify(page, never()).setError(anyString());
    }

    // --- helpers ----------------------------------------------------------------------------------------------------

    private void postPhoneAnswer() {
        fillInPhoneAnswer();
        authenticator.action(context);
    }

    /** What Keycloak's passkey script posts after the phone answered – the signature itself is fake. */
    private void fillInPhoneAnswer() {
        postedForm.clear();
        postedForm.add("action", "passkey");
        postedForm.add(WebAuthnConstants.CREDENTIAL_ID, Base64Url.encode("fake-credential-000".getBytes(StandardCharsets.UTF_8)));
        postedForm.add(WebAuthnConstants.CLIENT_DATA_JSON, Base64Url.encode("{}".getBytes(StandardCharsets.UTF_8)));
        postedForm.add(WebAuthnConstants.AUTHENTICATOR_DATA, Base64Url.encode(new byte[37]));
        postedForm.add(WebAuthnConstants.SIGNATURE, Base64Url.encode("fake-signature-000".getBytes(StandardCharsets.UTF_8)));
        postedForm.add(WebAuthnConstants.USER_HANDLE, Base64Url.encode(ERIKS_ID.getBytes(StandardCharsets.UTF_8)));
    }

    private void assertNobodyLoggedIn() {
        verify(context, never()).setUser(any());
        verify(context, never()).success();
        verify(context, never()).success(any());
    }

    /** One text for every failure, on the passkey page with a fresh challenge – never Keycloak's own error page. */
    private void assertTheOneFailureText() {
        verify(page).setError(PasskeyStep.FAILED);
        verify(page, never()).createWebAuthnErrorPage();
        verify(page, times(2)).createLoginWebAuthn();
    }
}
