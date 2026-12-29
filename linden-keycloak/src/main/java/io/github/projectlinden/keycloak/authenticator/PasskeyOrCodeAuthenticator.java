package io.github.projectlinden.keycloak.authenticator;

import io.github.projectlinden.keycloak.code.CodeGenerator;
import io.github.projectlinden.keycloak.code.KeyedHash;
import io.github.projectlinden.keycloak.timing.SameAnswerTime;
import jakarta.ws.rs.core.MultivaluedMap;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.Authenticator;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;

import java.time.Clock;
import java.util.Optional;

/**
 * The login (ADR-0012): the passkey first, a code by email as the way in on a new phone. This class only decides which
 * page comes next – the passkey lives in {@link PasskeyStep}, the code in {@link CodeSteps}.
 */
public final class PasskeyOrCodeAuthenticator implements Authenticator {

    private final CodeSteps codeSteps;

    public PasskeyOrCodeAuthenticator(KeyedHash keyedHash, CodeGenerator codeGenerator,
                                      SameAnswerTime sameAnswerTime, Clock clock) {
        this.codeSteps = new CodeSteps(keyedHash, codeGenerator, sameAnswerTime, clock);
    }

    @Override
    public void authenticate(AuthenticationFlowContext context) {
        // With prompt=login Keycloak's cookie step names the account still logged in here. A fresh login starts from
        // nobody: the passkey page lists no passkeys (rule E), and whoever logs in now may be someone else.
        context.clearUser();
        Optional<String> joiningAddress = CodeSteps.addressFromHint(context);
        if (joiningAddress.isPresent()) {
            codeSteps.showAddressStep(context, joiningAddress.get()); // a new person has no passkey yet
            return;
        }
        showPasskeyPage(context); // the passkey comes first
    }

    @Override
    public void action(AuthenticationFlowContext context) {
        MultivaluedMap<String, String> form = context.getHttpRequest().getDecodedFormParameters();
        String action = form.getFirst("action");
        switch (action == null ? "" : action) {
            case "passkey" -> new PasskeyStep(context.getSession()).check(context);
            case "code" -> { // "Use a code instead"
                PasskeyStep.forgetChallenge(context);
                codeSteps.startAgain(context);
            }
            case "back" -> { // "‹ Back" from the address step
                codeSteps.forget(context);
                showPasskeyPage(context);
            }
            case "send" -> codeSteps.send(context, form.getFirst("address"));
            case "check" -> codeSteps.check(context, form.getFirst("code"));
            case "resend" -> codeSteps.resend(context);
            case "change" -> codeSteps.change(context);
            default -> codeSteps.showAddressStep(context, null);
        }
        EarlierSession.endIfSomeoneElse(context); // after a passkey or a code – both succeed here
    }

    private static void showPasskeyPage(AuthenticationFlowContext context) {
        context.challenge(new PasskeyStep(context.getSession()).page(context, null));
    }

    @Override
    public boolean requiresUser() {
        return false; // nobody is known before this step – the passkey or the code says who it is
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
