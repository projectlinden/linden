package io.github.projectlinden.keycloak.authenticator;

import io.github.projectlinden.keycloak.code.CodeGenerator;
import io.github.projectlinden.keycloak.code.KeyedHash;
import io.github.projectlinden.keycloak.timing.SameAnswerTime;
import org.keycloak.Config;
import org.keycloak.authentication.Authenticator;
import org.keycloak.authentication.AuthenticatorFactory;
import org.keycloak.models.AuthenticationExecutionModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.provider.ProviderConfigProperty;

import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Tells Keycloak about the login step – the passkey first, or a code by email – and gives it the code key, read once,
 * at start-up.
 */
public final class PasskeyOrCodeAuthenticatorFactory implements AuthenticatorFactory {

    public static final String PROVIDER_ID = "passkey-or-code";
    static final String CODE_KEY_SETTING = "code-key";
    static final Duration ANSWER_TIME = Duration.ofSeconds(2);

    private ExecutorService emailSending;
    private PasskeyOrCodeAuthenticator authenticator;

    @Override
    public void init(Config.Scope settings) {
        KeyedHash keyedHash = new KeyedHash(codeKeyFrom(settings.get(CODE_KEY_SETTING)));
        emailSending = Executors.newVirtualThreadPerTaskExecutor();
        authenticator = new PasskeyOrCodeAuthenticator(
                keyedHash, new CodeGenerator(), new SameAnswerTime(ANSWER_TIME, emailSending), Clock.systemUTC());
    }

    /**
     * Missing or broken: Keycloak refuses to start – never a login without the key. The key itself is never shown.
     */
    private static byte[] codeKeyFrom(String configured) {
        if (configured == null || configured.isBlank()) {
            throw new IllegalStateException(
                    "The email code key is missing – set KC_SPI_AUTHENTICATOR__PASSKEY_OR_CODE__CODE_KEY");
        }
        try {
            return Base64.getDecoder().decode(configured.strip());
        } catch (IllegalArgumentException notBase64) {
            throw new IllegalStateException("The email code key is not valid Base64");
        }
    }

    @Override
    public Authenticator create(KeycloakSession session) {
        return authenticator;
    }

    @Override
    public void postInit(KeycloakSessionFactory sessionFactory) {
    }

    @Override
    public void close() {
        if (emailSending != null) {
            emailSending.shutdown(); // emails already on their way may finish
        }
    }

    @Override
    public String getId() {
        return PROVIDER_ID;
    }

    @Override
    public String getDisplayType() {
        return "Passkey or email code";
    }

    @Override
    public String getHelpText() {
        return "Logs in with a passkey, or a six-digit code sent by email.";
    }

    @Override
    public String getReferenceCategory() {
        return PROVIDER_ID;
    }

    @Override
    public boolean isConfigurable() {
        return false;
    }

    @Override
    public AuthenticationExecutionModel.Requirement[] getRequirementChoices() {
        return new AuthenticationExecutionModel.Requirement[]{
                AuthenticationExecutionModel.Requirement.REQUIRED,
                AuthenticationExecutionModel.Requirement.ALTERNATIVE,
                AuthenticationExecutionModel.Requirement.DISABLED
        };
    }

    @Override
    public boolean isUserSetupAllowed() {
        return false;
    }

    @Override
    public List<ProviderConfigProperty> getConfigProperties() {
        return List.of();
    }
}
