package io.github.projectlinden.keycloak.authenticator;

import org.jboss.logging.Logger;
import org.keycloak.email.EmailException;
import org.keycloak.email.EmailSenderProvider;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.models.utils.KeycloakModelUtils;
import org.keycloak.theme.Theme;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.stream.Collectors;

/**
 * Sends the code by email – in its own Keycloak session, so it may finish after the page has answered. Plain text only:
 * the words come from the email theme's messages ({@link CodeEmailText}), the sending from Keycloak's mail sender.
 */
public final class CodeEmail {

    private static final Logger LOG = Logger.getLogger(CodeEmail.class);
    private static final int MAX_CAUSES = 10;
    private static final int MAX_FRAMES = 12;

    private final KeycloakSessionFactory sessionFactory;

    public CodeEmail(KeycloakSessionFactory sessionFactory) {
        this.sessionFactory = sessionFactory;
    }

    /**
     * A failed send whose message we built ourselves – types and code lines only – so it is safe to log.
     */
    static final class CodeEmailFailure extends RuntimeException {
        CodeEmailFailure(String safeMessage) {
            super(safeMessage, null, false, false); // no cause kept, no stack trace needed
        }
    }

    /**
     * The sending as work for SameAnswerTime – plain values only (ids, the typed address, the code): the request's own
     * models must not cross threads. The account is looked up here, never in the request (same time for every address).
     */
    public Runnable sending(String code, String realmId, String typedAddress) {
        String spacedCode = spaced(code);
        return () -> {
            try {
                KeycloakModelUtils.runJobInTransaction(
                        sessionFactory, session -> sendIn(session, realmId, typedAddress, spacedCode));
            } catch (CodeEmailFailure failed) {
                LOG.warn("The code email could not be sent: " + failed.getMessage());
                throw failed;
            } catch (RuntimeException failed) {
                LOG.warn("The code email could not be sent: " + causeTypes(failed) + " – at " + whereItFailed(failed));
                throw failed;
            }
        };
    }

    static String spaced(String code) {
        return code.substring(0, 3) + " " + code.substring(3);
    }

    /**
     * The failure's types only – e.g. "EmailException <- MailConnectException". Never a message: it can hold the address.
     */
    static String causeTypes(Throwable failure) {
        List<String> types = new ArrayList<>();
        for (Throwable cause = failure; cause != null && types.size() < MAX_CAUSES; cause = cause.getCause()) {
            types.add(cause.getClass().getSimpleName());
        }
        return String.join(" <- ", types);
    }

    /**
     * Where the innermost failure happened – code lines only (class, method, line), never its message.
     */
    static String whereItFailed(Throwable failure) {
        Throwable innermost = failure;
        for (int depth = 0; depth < MAX_CAUSES && innermost.getCause() != null; depth++) {
            innermost = innermost.getCause();
        }
        return Arrays.stream(innermost.getStackTrace())
                .limit(MAX_FRAMES)
                .map(StackTraceElement::toString)
                .collect(Collectors.joining(" | "));
    }

    static void sendIn(KeycloakSession session, String realmId, String typedAddress, String spacedCode) {
        RealmModel realm = session.realms().getRealm(realmId);
        if (realm == null) {
            return;
        }
        session.getContext().setRealm(realm); // first: Keycloak's own lookups ask the session for its realm
        UserModel user = session.users().getUserByEmail(realm, typedAddress);
        if (user == null || !user.isEnabled()) {
            return; // no account (or a disabled one): nothing is sent – and nobody can tell, the page already answered
        }
        try {
            Properties messages = session.theme().getTheme(Theme.Type.EMAIL).getEnhancedMessages(realm, Locale.ENGLISH);
            CodeEmailText email = CodeEmailText.from(messages, spacedCode);
            session.getProvider(EmailSenderProvider.class)
                    .send(realm.getSmtpConfig(), user, email.subject(), email.body(), null); // null: no HTML part
        } catch (EmailException | IOException failed) {
            // The mail server's message can hold the address – only types and code lines go on.
            throw new CodeEmailFailure(causeTypes(failed) + " – at " + whereItFailed(failed));
        }
    }
}
