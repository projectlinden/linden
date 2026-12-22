package io.github.projectlinden.keycloak.authenticator;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;
import org.keycloak.models.SingleUseObjectProvider;
import org.keycloak.sessions.AuthenticationSessionModel;

/** Stand-ins for Keycloak's stores that keep their entries in plain maps – so a test can look inside. */
final class KeycloakFakes {

    private KeycloakFakes() {}

    static AuthenticationSessionModel authSessionKeepingNotesIn(Map<String, String> notes) {
        AuthenticationSessionModel authSession = mock(AuthenticationSessionModel.class);
        doAnswer(call -> notes.put(call.getArgument(0), call.getArgument(1)))
                .when(authSession).setAuthNote(anyString(), anyString());
        doAnswer(call -> notes.remove(call.<String>getArgument(0)))
                .when(authSession).removeAuthNote(anyString());
        when(authSession.getAuthNote(anyString())).thenAnswer(call -> notes.get(call.<String>getArgument(0)));
        return authSession;
    }

    static SingleUseObjectProvider singleUseObjectsKeepingEntriesIn(Map<String, Map<String, String>> entries) {
        SingleUseObjectProvider store = mock(SingleUseObjectProvider.class);
        doAnswer(call -> entries.put(call.getArgument(0), call.getArgument(2)))
                .when(store).put(anyString(), anyLong(), anyMap());
        when(store.get(anyString())).thenAnswer(call -> entries.get(call.<String>getArgument(0)));
        return store;
    }
}
