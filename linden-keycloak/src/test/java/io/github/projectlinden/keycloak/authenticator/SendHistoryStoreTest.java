package io.github.projectlinden.keycloak.authenticator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.projectlinden.keycloak.code.SendHistory;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.keycloak.models.SingleUseObjectProvider;
import org.mockito.ArgumentCaptor;

class SendHistoryStoreTest {

    private static final String FINGERPRINT = "fake-fingerprint-000";
    private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");

    private final SingleUseObjectProvider keycloakStore = mock(SingleUseObjectProvider.class);
    private final SendHistoryStore store = new SendHistoryStore(keycloakStore);

    @Test
    void historyFor_nothingStoredYet_allowsASend() {
        when(keycloakStore.get(anyString())).thenReturn(null);

        assertThat(store.historyFor(FINGERPRINT).allowsAnotherSend(NOW)).isTrue();
    }

    @Test
    void historyFor_readsWhatWasSaved() {
        SendHistory full = SendHistory.parse(null).withSend(NOW).withSend(NOW).withSend(NOW);
        when(keycloakStore.get("email-code-sends:" + FINGERPRINT)).thenReturn(Map.of("sends", full.stored()));

        assertThat(store.historyFor(FINGERPRINT).allowsAnotherSend(NOW)).isFalse();
    }

    @Test
    void historyFor_anEntryWithoutSends_allowsASend() {
        when(keycloakStore.get(anyString())).thenReturn(Map.of());

        assertThat(store.historyFor(FINGERPRINT).allowsAnotherSend(NOW)).isTrue();
    }

    @Test
    @SuppressWarnings("unchecked")
    void save_keepsTheHistoryForExactlyOneHour_underTheFingerprint() {
        SendHistory history = SendHistory.parse(null).withSend(NOW);
        ArgumentCaptor<Map<String, String>> notes = ArgumentCaptor.forClass(Map.class);

        store.save(FINGERPRINT, history);

        verify(keycloakStore).put(eq("email-code-sends:" + FINGERPRINT), eq(3600L), notes.capture());
        assertThat(notes.getValue()).containsExactly(Map.entry("sends", history.stored()));
    }

    @Test
    void save_thenHistoryFor_giveTheSameHistoryBack() {
        // A tiny in-memory stand-in for Keycloak's store: what save puts, get returns.
        Map<String, Map<String, String>> memory = new HashMap<>();
        doAnswer(call -> memory.put(call.getArgument(0), call.getArgument(2)))
                .when(keycloakStore).put(anyString(), anyLong(), anyMap());
        when(keycloakStore.get(anyString())).thenAnswer(call -> memory.get(call.<String>getArgument(0)));

        store.save(FINGERPRINT, SendHistory.parse(null).withSend(NOW).withSend(NOW).withSend(NOW));

        assertThat(store.historyFor(FINGERPRINT).allowsAnotherSend(NOW)).isFalse();
        assertThat(store.historyFor("fake-fingerprint-111").allowsAnotherSend(NOW)).isTrue();
    }
}
