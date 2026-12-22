package io.github.projectlinden.keycloak.authenticator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.sessions.AuthenticationSessionModel;

class AddressHintConditionTest {

    private final AuthenticationSessionModel authSession = mock(AuthenticationSessionModel.class);
    private final AuthenticationFlowContext context = mock(AuthenticationFlowContext.class);
    private final AddressHintCondition condition = new AddressHintCondition();

    @Test
    void matchCondition_aLoginWithAnAddress_isTrue() {
        // The join flow: the app opened the login with login_hint=<the address the person just typed>.
        givenHint("erik@example.com");

        assertThat(condition.matchCondition(context)).isTrue();
    }

    @Test
    void matchCondition_aLoginWithoutAnAddress_isFalse() {
        givenHint(null);

        assertThat(condition.matchCondition(context)).isFalse();
    }

    @Test
    void matchCondition_aBlankAddress_isFalse() {
        givenHint("   ");

        assertThat(condition.matchCondition(context)).isFalse();
    }

    @Test
    void requiresUser_isFalse_nobodyIsKnownYet() {
        assertThat(condition.requiresUser()).isFalse();
    }

    @Test
    void factory_handsOutOneCondition_andShowsNoSettings() {
        AddressHintConditionFactory factory = new AddressHintConditionFactory();

        assertThat(factory.getSingleton()).isSameAs(factory.getSingleton());
        assertThat(factory.create(null)).isSameAs(factory.getSingleton());
        assertThat(factory.isConfigurable()).isFalse();
        assertThat(factory.getId()).isEqualTo("conditional-address-hint");
    }

    @Test
    void factory_isRegisteredForKeycloak() throws IOException {
        String services;
        try (InputStream in = getClass().getClassLoader()
                .getResourceAsStream("META-INF/services/org.keycloak.authentication.AuthenticatorFactory")) {
            assertThat(in).as("the services file is missing").isNotNull();
            services = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertThat(services.lines()).contains(AddressHintConditionFactory.class.getName());
    }

    private void givenHint(String hint) {
        when(context.getAuthenticationSession()).thenReturn(authSession);
        when(authSession.getClientNote("login_hint")).thenReturn(hint);
    }
}
