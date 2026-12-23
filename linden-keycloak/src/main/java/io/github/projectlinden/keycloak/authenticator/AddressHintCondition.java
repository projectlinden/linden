package io.github.projectlinden.keycloak.authenticator;

import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.authenticators.conditional.ConditionalAuthenticator;
import org.keycloak.models.AuthenticatorConfigModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;

/**
 * Yes when the login came with an address (login_hint) – the join flow: then the code page comes first.
 */
public final class AddressHintCondition implements ConditionalAuthenticator {

    /**
     * Where Keycloak keeps the login_hint the app sent.
     */
    static final String LOGIN_HINT_NOTE = "login_hint";
    static final String NEGATE_SETTING = "negate";

    @Override
    public boolean matchCondition(AuthenticationFlowContext context) {
        String hint = context.getAuthenticationSession().getClientNote(LOGIN_HINT_NOTE);
        boolean cameWithAnAddress = hint != null && !hint.isBlank();
        return isNegated(context) ? !cameWithAnAddress : cameWithAnAddress;
    }

    /**
     * Only the exact word "true" negates – anything else, or no setting at all, means "not negated".
     */
    private static boolean isNegated(AuthenticationFlowContext context) {
        AuthenticatorConfigModel config = context.getAuthenticatorConfig();
        return config != null
                && config.getConfig() != null
                && Boolean.parseBoolean(config.getConfig().get(NEGATE_SETTING));
    }

    @Override
    public void authenticate(AuthenticationFlowContext context) {
    } // Keycloak never calls it for a condition

    @Override
    public void action(AuthenticationFlowContext context) {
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
