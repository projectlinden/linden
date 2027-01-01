package io.github.projectlinden.keycloak.authenticator;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.Authenticator;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserSessionModel;
import org.keycloak.protocol.LoginProtocol;
import org.keycloak.services.managers.AuthenticationManager;
import org.keycloak.sessions.AuthenticationSessionModel;
import org.mockito.MockedStatic;

/**
 * The browser flow's first step. Whether a fresh login is required is Keycloak's own check
 * ({@code requireReauthentication}) – here it is a stand-in; that {@code prompt=login} and an exceeded {@code max_age}
 * really lead there is checked against a real Keycloak in {@code KeycloakLoginIT}.
 */
class SessionCookieStepTest {

    private final AuthenticationFlowContext context = mock(AuthenticationFlowContext.class);
    private final KeycloakSession session = mock(KeycloakSession.class);
    private final RealmModel realm = mock(RealmModel.class);
    private final AuthenticationSessionModel login = mock(AuthenticationSessionModel.class);
    private final LoginProtocol protocol = mock(LoginProtocol.class);
    private final UserSessionModel annasSession = mock(UserSessionModel.class);
    private final AuthenticationManager.AuthResult annasCookie = mock(AuthenticationManager.AuthResult.class);
    private final Authenticator keycloaksCookieStep = mock(Authenticator.class);
    private final SessionCookieStep step = new SessionCookieStep(keycloaksCookieStep);

    private MockedStatic<AuthenticationManager> cookies;

    @BeforeEach
    void aBrowserWithAnnasLiveSession() {
        cookies = mockStatic(AuthenticationManager.class);
        cookies.when(() -> AuthenticationManager.authenticateIdentityCookie(any(), any(), anyBoolean()))
                .thenReturn(annasCookie);
        when(annasCookie.session()).thenReturn(annasSession);
        when(context.getSession()).thenReturn(session);
        when(context.getRealm()).thenReturn(realm);
        when(context.getAuthenticationSession()).thenReturn(login);
        when(login.getProtocol()).thenReturn("openid-connect");
        when(session.getProvider(LoginProtocol.class, "openid-connect")).thenReturn(protocol);
    }

    @AfterEach
    void closeTheStaticStandIn() {
        cookies.close();
    }

    // Keycloak 26.8.4: a selected account can't change during the login, and a reset selects it again – so when the
    // app asks for a fresh login (prompt=login, or max_age), nobody may be selected at all
    @Test
    void aFreshLoginRequired_selectsNobody_andStepsAside() {
        // given – prompt=login, or a login older than max_age: Keycloak's own check says "prove it again"
        when(protocol.requireReauthentication(annasSession, login)).thenReturn(true);

        // when
        step.authenticate(context);

        // then
        verify(context).attempted();
        verify(context, never()).setUser(any());
        verify(keycloaksCookieStep, never()).authenticate(any());
    }

    @Test
    void aLiveSessionWithoutAFreshLoginRequired_logsStraightIn_likeKeycloaksCookieStep() {
        // given
        when(protocol.requireReauthentication(annasSession, login)).thenReturn(false);

        // when
        step.authenticate(context);

        // then
        verify(keycloaksCookieStep).authenticate(context);
        verify(context, never()).attempted();
    }

    @Test
    void noSessionAtAll_isLeftToKeycloaksCookieStep() {
        // given
        cookies.when(() -> AuthenticationManager.authenticateIdentityCookie(any(), any(), anyBoolean())).thenReturn(null);

        // when
        step.authenticate(context);

        // then
        verify(keycloaksCookieStep).authenticate(context);
    }
}
