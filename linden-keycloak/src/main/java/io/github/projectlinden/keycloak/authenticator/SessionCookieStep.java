package io.github.projectlinden.keycloak.authenticator;

import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.Authenticator;
import org.keycloak.authentication.authenticators.browser.CookieAuthenticator;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.protocol.LoginProtocol;
import org.keycloak.services.managers.AuthenticationManager;
import org.keycloak.sessions.AuthenticationSessionModel;

/**
 * The browser flow's first step: a live Keycloak session logs you straight in – exactly Keycloak's own cookie step –
 * <b>except when the app asks for a fresh login</b> ({@code prompt=login}, or a login older than {@code max_age}). Then
 * it selects <b>nobody</b> and steps aside, and {@link PasskeyOrCodeAuthenticator} logs in whoever proves it – which may
 * be someone else than the person still logged in on this browser (an unfinished logout, SEC-007).
 *
 * <p>Why not Keycloak's {@code auth-cookie}: with a fresh login required it still <i>selects</i> the logged-in account,
 * and since Keycloak 26.8.4 a selected account can't change during the login ("cannot change without resetting
 * authentication"), while a reset runs the cookie step again and selects it again – an endless loop. Whether a fresh
 * login is required is decided by <b>the same check Keycloak's cookie step uses</b>
 * ({@link LoginProtocol#requireReauthentication}) – we parse no parameter ourselves (security chat, 2027-01-01).
 */
final class SessionCookieStep implements Authenticator {

    private final Authenticator keycloaksCookieStep;

    SessionCookieStep() {
        this(new CookieAuthenticator());
    }

    /**
     * For tests: Keycloak's cookie step replaced by a stand-in.
     */
    SessionCookieStep(Authenticator keycloaksCookieStep) {
        this.keycloaksCookieStep = keycloaksCookieStep;
    }

    @Override
    public void authenticate(AuthenticationFlowContext context) {
        if (aFreshLoginIsRequired(context)) {
            context.attempted(); // nobody selected – the next step asks for a passkey or a code
            return;
        }
        keycloaksCookieStep.authenticate(context);
    }

    /**
     * Whether there is a live session in this browser that the app nevertheless wants proven again. No session at all
     * is {@code false}: Keycloak's cookie step finds none either, and steps aside by itself.
     */
    private static boolean aFreshLoginIsRequired(AuthenticationFlowContext context) {
        KeycloakSession session = context.getSession();
        AuthenticationManager.AuthResult liveSession =
                AuthenticationManager.authenticateIdentityCookie(session, context.getRealm(), true);
        if (liveSession == null) {
            return false;
        }
        AuthenticationSessionModel login = context.getAuthenticationSession();
        LoginProtocol protocol = session.getProvider(LoginProtocol.class, login.getProtocol());
        return protocol.requireReauthentication(liveSession.session(), login);
    }

    @Override
    public void action(AuthenticationFlowContext context) {
        keycloaksCookieStep.action(context);
    }

    @Override
    public boolean requiresUser() {
        return false;
    }

    @Override
    public boolean configuredFor(KeycloakSession session, RealmModel realm, UserModel user) {
        return true;
    }

    @Override
    public void setRequiredActions(KeycloakSession session, RealmModel realm, UserModel user) {
    }

    @Override
    public void close() {
    }
}
