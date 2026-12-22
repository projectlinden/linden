package io.github.projectlinden.keycloak.authenticator;

import io.github.projectlinden.keycloak.code.AddressFingerprint;
import io.github.projectlinden.keycloak.code.CodeGenerator;
import io.github.projectlinden.keycloak.code.IssuedCode;
import io.github.projectlinden.keycloak.code.KeyedHash;
import io.github.projectlinden.keycloak.code.SendHistory;
import io.github.projectlinden.keycloak.timing.SameAnswerTime;
import jakarta.ws.rs.core.MultivaluedMap;
import jakarta.ws.rs.core.Response;
import org.jboss.logging.Logger;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.Authenticator;
import org.keycloak.forms.login.LoginFormsProvider;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;

import java.time.Clock;
import java.time.Instant;
import java.util.regex.Pattern;

/**
 * Logs in with a code sent by email. Every typed address gets the same pages in the same time (rule E).
 */
public final class EmailCodeAuthenticator implements Authenticator {

    static final String PAGE = "email-code.ftl";
    static final String ADDRESS_INVALID = "emailCodeAddressInvalid";
    static final String LIMIT_REACHED = "emailCodeLimit";

    private static final int MAX_ADDRESS_LENGTH = 254;
    /**
     * Something@something, no spaces – the real check is whether an email arrives.
     */
    private static final Pattern PLAUSIBLE_ADDRESS = Pattern.compile("[^@\\s]+@[^@\\s]+");
    private static final Logger LOG = Logger.getLogger(EmailCodeAuthenticator.class);

    private final KeyedHash keyedHash;
    private final CodeGenerator codeGenerator;
    private final SameAnswerTime sameAnswerTime;
    private final Clock clock;

    public EmailCodeAuthenticator(KeyedHash keyedHash, CodeGenerator codeGenerator,
                                  SameAnswerTime sameAnswerTime, Clock clock) {
        this.keyedHash = keyedHash;
        this.codeGenerator = codeGenerator;
        this.sameAnswerTime = sameAnswerTime;
        this.clock = clock;
    }

    @Override
    public void authenticate(AuthenticationFlowContext context) {
        context.challenge(addressPage(context, null, null));
    }

    @Override
    public void action(AuthenticationFlowContext context) {
        MultivaluedMap<String, String> form = context.getHttpRequest().getDecodedFormParameters();
        if ("send".equals(form.getFirst("action"))) {
            sendCode(context, form.getFirst("address"));
        } else {
            context.challenge(addressPage(context, null, null)); // check, resend, change: 4d
        }
    }

    private void sendCode(AuthenticationFlowContext context, String typed) {
        IssuedCodeNotes notes = new IssuedCodeNotes(context.getAuthenticationSession());
        notes.clear(); // a new address forgets any earlier code
        String typedAddress = typed == null ? "" : typed.strip();
        if (typedAddress.length() > MAX_ADDRESS_LENGTH) {
            context.challenge(addressPage(context, null, ADDRESS_INVALID)); // too long to show back
            return;
        }
        if (!PLAUSIBLE_ADDRESS.matcher(typedAddress).matches()) {
            context.challenge(addressPage(context, typedAddress, ADDRESS_INVALID));
            return;
        }
        notes.saveTypedAddress(typedAddress);

        Instant now = clock.instant();
        String fingerprint = AddressFingerprint.of(typedAddress, keyedHash);
        SendHistoryStore sendHistories = new SendHistoryStore(context.getSession().singleUseObjects());
        SendHistory history = sendHistories.historyFor(fingerprint);
        if (!history.allowsAnotherSend(now)) {
            sameAnswerTime.run(() -> {
            });
            context.challenge(addressPage(context, typedAddress, LIMIT_REACHED));
            return;
        }
        sendHistories.save(fingerprint, history.withSend(now));

        String code = codeGenerator.newCode();
        notes.save(IssuedCode.issue(keyedHash.hash(code), now));
        CodeEmail codeEmail = new CodeEmail(context.getSession().getKeycloakSessionFactory());
        if (sameAnswerTime.run(codeEmail.sending(code, context.getRealm().getId(), typedAddress))
                == SameAnswerTime.Outcome.FAILED) {
            LOG.warn("A code email could not be sent"); // never the address, never the cause
        }
        context.challenge(codePage(context, typedAddress));
    }

    private static Response addressPage(AuthenticationFlowContext context, String typedAddress, String errorKey) {
        LoginFormsProvider page = context.form().setAttribute("step", "address");
        if (typedAddress != null) {
            page.setAttribute("typedAddress", typedAddress);
        }
        if (errorKey != null) {
            page.setError(errorKey);
        }
        return page.createForm(PAGE);
    }

    private static Response codePage(AuthenticationFlowContext context, String typedAddress) {
        return context.form()
                .setAttribute("step", "code")
                .setAttribute("typedAddress", typedAddress)
                .createForm(PAGE);
    }

    @Override
    public boolean requiresUser() {
        return false; // the address is asked here, not by an earlier step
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
