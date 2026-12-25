package io.github.projectlinden.keycloak.authenticator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.keycloak.Config;

class PasskeyOrCodeAuthenticatorFactoryTest {

    private static final String GOOD_KEY = Base64.getEncoder()
            .encodeToString("fake-code-key-000-000-000-000-00".getBytes(StandardCharsets.UTF_8));
    private static final String SHORT_KEY = Base64.getEncoder()
            .encodeToString("fake-key-short-0".getBytes(StandardCharsets.UTF_8));

    private final PasskeyOrCodeAuthenticatorFactory factory = new PasskeyOrCodeAuthenticatorFactory();

    @AfterEach
    void stopTheFactory() {
        factory.close();
    }

    @Test
    void init_withAGoodKey_givesOneAuthenticatorForEveryLogin() {
        factory.init(settingsWithKey(GOOD_KEY));

        assertThat(factory.create(null)).isInstanceOf(PasskeyOrCodeAuthenticator.class).isSameAs(factory.create(null));
    }

    @Test
    void init_withoutAKey_refusesToStart() {
        for (String missing : new String[] {null, "", "   "}) {
            assertThatThrownBy(() -> factory.init(settingsWithKey(missing)))
                    .as(String.valueOf(missing))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("missing");
        }
    }

    @Test
    void init_withAShortKey_refusesToStart() {
        assertThatThrownBy(() -> factory.init(settingsWithKey(SHORT_KEY)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("32 bytes");
    }

    @Test
    void init_withAKeyThatIsNotBase64_refusesToStart_withoutShowingTheKey() {
        String broken = "fake-key-not-base64-!!-000";

        assertThatThrownBy(() -> factory.init(settingsWithKey(broken)))
                .isInstanceOf(IllegalStateException.class)
                .hasNoCause()
                .message()
                .doesNotContain(broken);
    }

    @Test
    void getId_namesWhatItDoes_neverTheProductOrTheCodeName() {
        assertThat(factory.getId()).isEqualTo("passkey-or-code");
    }

    @Test
    void isConfigurable_isFalse_soTheKeyNeverShowsInTheAdminConsole() {
        assertThat(factory.isConfigurable()).isFalse();
        assertThat(factory.getConfigProperties()).isEmpty();
    }

    @Test
    void close_beforeInit_doesNotFail() {
        assertThatCode(new PasskeyOrCodeAuthenticatorFactory()::close).doesNotThrowAnyException();
    }

    @Test
    void theFactory_isRegisteredForKeycloak() throws IOException {
        String services;
        try (InputStream in = getClass().getClassLoader()
                .getResourceAsStream("META-INF/services/org.keycloak.authentication.AuthenticatorFactory")) {
            assertThat(in).as("the services file is missing").isNotNull();
            services = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertThat(services.lines()).contains(PasskeyOrCodeAuthenticatorFactory.class.getName());
    }

    private static Config.Scope settingsWithKey(String key) {
        Config.Scope settings = mock(Config.Scope.class);
        when(settings.get("code-key")).thenReturn(key);
        return settings;
    }
}
