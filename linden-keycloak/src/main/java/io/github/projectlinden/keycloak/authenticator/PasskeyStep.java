package io.github.projectlinden.keycloak.authenticator;

import jakarta.ws.rs.core.MultivaluedMap;
import jakarta.ws.rs.core.Response;
import org.keycloak.WebAuthnConstants;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.authenticators.browser.WebAuthnPasswordlessAuthenticator;
import org.keycloak.events.Errors;
import org.keycloak.forms.login.LoginFormsProvider;
import org.keycloak.models.KeycloakSession;
import org.keycloak.utils.StringUtil;

/**
 * The passkey page, checked by Keycloak's own passkey code (ADR-0012 point 7). Keycloak keeps the challenge, the
 * origin and relying-party check, user verification, the signature and the sign count; this class only decides what
 * reaches that code and what the person sees afterwards – one page, one failure text (rule E).
 */
final class PasskeyStep extends WebAuthnPasswordlessAuthenticator {

    /** The one text for every failure – never Keycloak's "not registered", "disabled" or "locked" (rule E). */
    static final String FAILED = "passkeyFailed";

    PasskeyStep(KeycloakSession session) {
        super(session);
    }

    /**
     * The passkey page with a fresh challenge. It never knows the account, so it lists no passkeys (rule E).
     */
    Response page(AuthenticationFlowContext context, String errorKey) {
        LoginFormsProvider page = fillContextForm(context);
        if (page == null) {
            // Keycloak returns no page only when an account is already known – our step never knows one here.
            throw new IllegalStateException("The passkey page must not know the account");
        }
        if (errorKey != null) {
            page.setError(errorKey);
        }
        return page.createLoginWebAuthn();
    }

    /**
     * Hands the phone's answer to Keycloak – but only an answer from the phone, nothing else the browser sent.
     */
    void check(AuthenticationFlowContext context) {
        MultivaluedMap<String, String> form = context.getHttpRequest().getDecodedFormParameters();
        if (StringUtil.isNotBlank(form.getFirst(WebAuthnConstants.ERROR))) {
            context.challenge(page(context, null)); // the person cancelled on the phone – not a mistake
            return;
        }
        boolean typedAUsername = form.containsKey(WebAuthnConstants.USER_NAME); // Keycloak would look it up (rule E)
        boolean noAccountFromThePhone = StringUtil.isBlank(form.getFirst(WebAuthnConstants.USER_HANDLE));
        if (typedAUsername || noAccountFromThePhone || form.containsKey("cancel")) {
            showFailed(context);
            return;
        }
        action(context);
    }

    /**
     * Forgets the challenge of a passkey page the person left.
     */
    static void forgetChallenge(AuthenticationFlowContext context) {
        context.getAuthenticationSession().removeAuthNote(WebAuthnConstants.AUTH_CHALLENGE_NOTE);
    }

    /**
     * Every failure Keycloak finds – a bad signature, a deleted account, a wrong origin – gets the same page and
     * text. Shown as a plain page, never reported as a failed login: Keycloak's lockout must never see passkeys.
     */
    @Override
    protected void setErrorResponse(AuthenticationFlowContext context, String errorCase, String errorMessage,
                                    Object... parameters) {
        context.getEvent().error(Errors.INVALID_USER_CREDENTIALS); // the audit trail keeps the failure, not the reason
        showFailed(context);
    }

    private void showFailed(AuthenticationFlowContext context) {
        context.challenge(page(context, FAILED));
    }
}
