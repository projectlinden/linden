package io.github.projectlinden.keycloak.authenticator;

import io.github.projectlinden.keycloak.code.SendHistory;
import org.keycloak.models.SingleUseObjectProvider;

import java.util.Map;

/**
 * Where the send counter lives: Keycloak's short-lived store, shared by every login window, gone after an hour.
 */
public final class SendHistoryStore {

    static final String KEY_PREFIX = "email-code-sends:";
    static final String SENDS_NOTE = "sends";

    private final SingleUseObjectProvider keycloakStore;

    public SendHistoryStore(SingleUseObjectProvider keycloakStore) {
        this.keycloakStore = keycloakStore;
    }

    public SendHistory historyFor(String addressFingerprint) {
        Map<String, String> notes = keycloakStore.get(KEY_PREFIX + addressFingerprint);
        return SendHistory.parse(notes == null ? null : notes.get(SENDS_NOTE));
    }

    public void save(String addressFingerprint, SendHistory history) {
        keycloakStore.put(
                KEY_PREFIX + addressFingerprint,
                SendHistory.WINDOW.toSeconds(),
                Map.of(SENDS_NOTE, history.stored()));
    }
}
