package io.github.projectlinden.keycloak.authenticator;

import io.github.projectlinden.keycloak.code.AddressFingerprint;
import io.github.projectlinden.keycloak.code.CodeCheck;
import io.github.projectlinden.keycloak.code.CodeGenerator;
import io.github.projectlinden.keycloak.code.IssuedCode;
import io.github.projectlinden.keycloak.code.KeyedHash;
import io.github.projectlinden.keycloak.code.SendHistory;
import io.github.projectlinden.keycloak.timing.SameAnswerTime;
import jakarta.ws.rs.core.Response;
import org.jboss.logging.Logger;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.forms.login.LoginFormsProvider;
import org.keycloak.models.UserModel;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Logging in with a code sent by email (ADR-0012): the address step and the code step. Every typed address gets the
 * same pages in the same time (rule E).
 */
final class CodeSteps {

    static final String PAGE = "email-code.ftl";
    static final String ADDRESS_INVALID = "emailCodeAddressInvalid";
    static final String LIMIT_REACHED = "emailCodeLimit";
    static final String CODE_WRONG = "emailCodeWrong";
    static final String CODE_USED_UP = "emailCodeUsedUp";
    static final String CODE_EXPIRED = "emailCodeExpired";

    private static final int MAX_ADDRESS_LENGTH = 254;
    /**
     * Something@something, no spaces – the real check is whether an email arrives.
     */
    private static final Pattern PLAUSIBLE_ADDRESS = Pattern.compile("[^@\\s]+@[^@\\s]+");

    /**
     * Where Keycloak keeps the login request's {@code login_hint} – the app sends the address when someone joins.
     */
    private static final String LOGIN_HINT_NOTE = "login_hint";

    private static final Logger LOG = Logger.getLogger(CodeSteps.class);

    private final KeyedHash keyedHash;
    private final CodeGenerator codeGenerator;
    private final SameAnswerTime sameAnswerTime;
    private final Clock clock;

    CodeSteps(KeyedHash keyedHash, CodeGenerator codeGenerator, SameAnswerTime sameAnswerTime, Clock clock) {
        this.keyedHash = keyedHash;
        this.codeGenerator = codeGenerator;
        this.sameAnswerTime = sameAnswerTime;
        this.clock = clock;
    }

    /**
     * The one place that decides whether something looks like an address – for typed addresses and for hints.
     */
    private static boolean isPlausible(String strippedAddress) {
        return strippedAddress.length() <= MAX_ADDRESS_LENGTH
                && PLAUSIBLE_ADDRESS.matcher(strippedAddress).matches();
    }

    /**
     * The address the app sent with the login (joining), if it looks like one.
     */
    static Optional<String> addressFromHint(AuthenticationFlowContext context) {
        String hint = context.getAuthenticationSession().getClientNote(LOGIN_HINT_NOTE);
        String strippedHint = hint == null ? "" : hint.strip();
        return isPlausible(strippedHint) ? Optional.of(strippedHint) : Optional.empty();
    }

    /**
     * The address step, the field filled in if an address is given. Only fills in – never sends a code by itself.
     */
    void showAddressStep(AuthenticationFlowContext context, String address) {
        context.challenge(addressPage(context, address, null));
    }

    /**
     * Forgets any code in this login window.
     */
    void forget(AuthenticationFlowContext context) {
        new IssuedCodeNotes(context.getAuthenticationSession()).clear();
    }

    /**
     * "Use a code instead": an empty address step, nothing from before.
     */
    void startAgain(AuthenticationFlowContext context) {
        forget(context);
        showAddressStep(context, null);
    }

    /**
     * "Not right? Change it": the typo is fixed in place, not typed again.
     */
    void change(AuthenticationFlowContext context) {
        IssuedCodeNotes notes = new IssuedCodeNotes(context.getAuthenticationSession());
        String previousAddress = notes.typedAddress().orElse(null);
        notes.clear();
        showAddressStep(context, previousAddress);
    }

    /**
     * "Send a new code" – counts like any send.
     */
    void resend(AuthenticationFlowContext context) {
        new IssuedCodeNotes(context.getAuthenticationSession()).typedAddress().ifPresentOrElse(
                typedAddress -> send(context, typedAddress),
                () -> showAddressStep(context, null));
    }

    void check(AuthenticationFlowContext context, String typedCode) {
        IssuedCodeNotes notes = new IssuedCodeNotes(context.getAuthenticationSession());
        Optional<IssuedCode> issued = notes.load();
        Optional<String> typedAddress = notes.typedAddress();
        if (issued.isEmpty() || typedAddress.isEmpty()) {
            notes.clear();
            showAddressStep(context, null); // no code in this window: start again
            return;
        }
        CodeCheck check = issued.get().check(typedCode == null ? "" : typedCode, keyedHash, clock.instant());
        notes.save(check.code());
        switch (check.result()) {
            case CORRECT -> logIn(context, notes, typedAddress.get(), check.code());
            case WRONG -> context.challenge(codePage(context, typedAddress.get(), CODE_WRONG));
            case USED_UP -> context.challenge(codePage(context, typedAddress.get(), CODE_USED_UP));
            case EXPIRED -> context.challenge(codePage(context, typedAddress.get(), CODE_EXPIRED));
        }
    }

    private void logIn(AuthenticationFlowContext context, IssuedCodeNotes notes, String typedAddress, IssuedCode code) {
        UserModel user = context.getSession().users().getUserByEmail(context.getRealm(), typedAddress);
        if (user == null || !user.isEnabled()) {
            // Only reachable by guessing a code that was never sent – it must look and count like a wrong one.
            notes.save(IssuedCode.restore(code.hash(), code.expiresAt(), code.wrongTries() + 1));
            context.challenge(codePage(context, typedAddress, CODE_WRONG));
            return;
        }
        notes.clear();
        user.setEmailVerified(true); // the right code proves the address
        context.setUser(user);
        context.success();
    }

    void send(AuthenticationFlowContext context, String typed) {
        IssuedCodeNotes notes = new IssuedCodeNotes(context.getAuthenticationSession());
        notes.clear(); // a new address forgets any earlier code
        String typedAddress = typed == null ? "" : typed.strip();

        if (!isPlausible(typedAddress)) {
            String shownBack = typedAddress.length() > MAX_ADDRESS_LENGTH ? null : typedAddress; // too long to show back
            context.challenge(addressPage(context, shownBack, ADDRESS_INVALID));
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
        context.challenge(codePage(context, typedAddress, null));
    }

    private static Response addressPage(AuthenticationFlowContext context, String typedAddress, String errorKey) {
        LoginFormsProvider page = context.form()
                .setAttribute("step", "address")
                .setAttribute("canGoBack", addressFromHint(context).isEmpty()); // joining: no passkey to go back to
        if (typedAddress != null) {
            page.setAttribute("typedAddress", typedAddress);
        }
        if (errorKey != null) {
            page.setError(errorKey);
        }
        return page.createForm(PAGE);
    }

    private static Response codePage(AuthenticationFlowContext context, String typedAddress, String errorKey) {
        LoginFormsProvider page = context.form()
                .setAttribute("step", "code")
                .setAttribute("typedAddress", typedAddress)
                .setAttribute("codeNoLongerWorks", CODE_USED_UP.equals(errorKey) || CODE_EXPIRED.equals(errorKey));
        if (errorKey != null) {
            page.setError(errorKey);
        }
        return page.createForm(PAGE);
    }
}
