package io.github.projectlinden.keycloak.authenticator;

import org.keycloak.email.EmailException;
import org.keycloak.email.EmailTemplateProvider;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.models.utils.KeycloakModelUtils;

import java.util.List;
import java.util.Map;

/**
 * Sends the code by email – in its own Keycloak session, so it may finish after the page has answered.
 */
public final class CodeEmail {

    static final String SUBJECT_KEY = "emailCodeSubject";
    static final String TEMPLATE = "email-code.ftl";

    private final KeycloakSessionFactory sessionFactory;

    public CodeEmail(KeycloakSessionFactory sessionFactory) {
        this.sessionFactory = sessionFactory;
    }

    /**
     * The sending as work for SameAnswerTime – ids only: the request's own models must not cross threads.
     */
    public Runnable sending(String code, String realmId, String typedAddress) {
        String spacedCode = spaced(code);
        return () -> KeycloakModelUtils.runJobInTransaction(
                sessionFactory, session -> sendIn(session, realmId, typedAddress, spacedCode));
    }

    static String spaced(String code) {
        return code.substring(0, 3) + " " + code.substring(3);
    }

    static void sendIn(KeycloakSession session, String realmId, String typedAddress, String spacedCode) {
        RealmModel realm = session.realms().getRealm(realmId);
        if (realm == null) {
            return;
        }
        UserModel user = session.users().getUserByEmail(realm, typedAddress);
        if (user == null || !user.isEnabled()) {
            return; // no account (or a disabled one): nothing is sent – and nobody can tell, the page already answered
        }
        session.getContext().setRealm(realm);
        try {
            session.getProvider(EmailTemplateProvider.class)
                    .setRealm(realm)
                    .setUser(user)
                    .send(SUBJECT_KEY, List.of(spacedCode), TEMPLATE, Map.of("code", spacedCode));
        } catch (EmailException failed) {
            // The mail server's message can hold the address – only the kind of failure goes on.
            throw new IllegalStateException("The code email could not be sent (" + failed.getClass().getSimpleName() + ")");
        }
    }
}
