package io.github.projectlinden.keycloak.authenticator;

import io.github.projectlinden.keycloak.code.AddressFingerprint;
import io.github.projectlinden.keycloak.code.CodeCheck;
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
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Logs in with a passkey first, or with a code sent by email (ADR-0012). Every typed address gets the same pages in the
 * same time (rule E).
 */
public final class EmailCodeAuthenticator implements Authenticator {

    static final String PAGE = "email-code.ftl";
    static final String ADDRESS_INVALID = "emailCodeAddressInvalid";
    static final String LIMIT_REACHED = "emailCodeLimit";
    static final String CODE_WRONG = "emailCodeWrong";
    static final String CODE_USED_UP = "emailCodeUsedUp";
    static final String CODE_EXPIRED = "emailCodeExpired";
    static final String PASSKEY_FAILED = "passkeyFailed";

    private static final int MAX_ADDRESS_LENGTH = 254;
    /**
     * Something@something, no spaces – the real check is whether an email arrives.
     */
    private static final Pattern PLAUSIBLE_ADDRESS = Pattern.compile("[^@\\s]+@[^@\\s]+");

    /**
     * The one place that decides whether something looks like an address – for typed addresses and for hints.
     */
    private static boolean isPlausible(String strippedAddress) {
        return strippedAddress.length() <= MAX_ADDRESS_LENGTH
                && PLAUSIBLE_ADDRESS.matcher(strippedAddress).matches();
    }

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
        String hint = context.getAuthenticationSession().getClientNote(AddressHintCondition.LOGIN_HINT_NOTE);
        String strippedHint = hint == null ? "" : hint.strip();
        if (isPlausible(strippedHint)) {
            // Joining: a new person has no passkey yet. Only fills in – never sends a code by itself.
            context.challenge(addressPage(context, strippedHint, null));
            return;
        }
        context.challenge(new PasskeyStep(context.getSession()).page(context, null)); // the passkey comes first
    }

    @Override
    public void action(AuthenticationFlowContext context) {
        MultivaluedMap<String, String> form = context.getHttpRequest().getDecodedFormParameters();
        IssuedCodeNotes notes = new IssuedCodeNotes(context.getAuthenticationSession());
        String action = form.getFirst("action");
        switch (action == null ? "" : action) {
            case "passkey" -> new PasskeyStep(context.getSession()).check(context);
            case "code" -> { // "Use a code instead"
                PasskeyStep.forgetChallenge(context);
                notes.clear();
                context.challenge(addressPage(context, null, null));
            }
            case "back" -> { // "‹ Back" from the address step
                notes.clear();
                context.challenge(new PasskeyStep(context.getSession()).page(context, null));
            }
            case "send" -> sendCode(context, form.getFirst("address"));
            case "check" -> checkCode(context, notes, form.getFirst("code"));
            case "resend" -> notes.typedAddress().ifPresentOrElse(
                    typedAddress -> sendCode(context, typedAddress),
                    () -> context.challenge(addressPage(context, null, null)));
            case "change" -> {
                String previousAddress = notes.typedAddress().orElse(null);
                notes.clear();
                context.challenge(addressPage(context, previousAddress, null)); // the typo is fixed in place, not typed again
            }
            default -> context.challenge(addressPage(context, null, null));
        }
    }

    private void checkCode(AuthenticationFlowContext context, IssuedCodeNotes notes, String typedCode) {
        Optional<IssuedCode> issued = notes.load();
        Optional<String> typedAddress = notes.typedAddress();
        if (issued.isEmpty() || typedAddress.isEmpty()) {
            notes.clear();
            context.challenge(addressPage(context, null, null)); // no code in this window: start again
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

    private void sendCode(AuthenticationFlowContext context, String typed) {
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
        LoginFormsProvider page = context.form().setAttribute("step", "address");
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
