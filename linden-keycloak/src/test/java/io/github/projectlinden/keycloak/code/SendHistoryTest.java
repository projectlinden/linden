package io.github.projectlinden.keycloak.code;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class SendHistoryTest {

    private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");

    @Test
    void anEmptyHistory_allowsASend() {
        assertThat(SendHistory.parse(null).allowsAnotherSend(NOW)).isTrue();
        assertThat(SendHistory.parse("").allowsAnotherSend(NOW)).isTrue();
    }

    @Test
    void threeSendsWithinAnHour_allowNoFourth() {
        SendHistory history = SendHistory.parse(null)
                .withSend(NOW)
                .withSend(NOW.plusSeconds(60))
                .withSend(NOW.plusSeconds(120));

        assertThat(history.allowsAnotherSend(NOW.plusSeconds(180))).isFalse();
    }

    @Test
    void aSendOlderThanAnHour_noLongerCounts() {
        SendHistory history = SendHistory.parse(null)
                .withSend(NOW)
                .withSend(NOW.plusSeconds(60))
                .withSend(NOW.plusSeconds(120));

        // Exactly one hour after the first send, it no longer counts – one more is allowed.
        assertThat(history.allowsAnotherSend(NOW.plusSeconds(3600))).isTrue();
        assertThat(history.allowsAnotherSend(NOW.plusSeconds(3599))).isFalse();
    }

    @Test
    void stored_andParse_giveTheSameHistoryBack() {
        SendHistory history = SendHistory.parse(null).withSend(NOW).withSend(NOW.plusSeconds(60));

        SendHistory again = SendHistory.parse(history.stored());

        assertThat(again.withSend(NOW.plusSeconds(120)).allowsAnotherSend(NOW.plusSeconds(180))).isFalse();
        assertThat(again.allowsAnotherSend(NOW.plusSeconds(180))).isTrue();
    }

    @Test
    void stored_keepsOnlySendsFromTheLastHour() {
        SendHistory history = SendHistory.parse(null).withSend(NOW).withSend(NOW.plusSeconds(4000));

        assertThat(history.stored()).doesNotContain(String.valueOf(NOW.getEpochSecond()));
    }

    @Test
    void stored_holdsOnlyTimes_noAddress() {
        SendHistory history = SendHistory.parse(null).withSend(NOW);

        assertThat(history.stored()).matches("[0-9,]+");
    }

    @Test
    void parse_skipsWhatIsNotATime() {
        SendHistory history = SendHistory.parse("not-a-time," + NOW.getEpochSecond());

        // The one real send still counts; the broken part is ignored instead of crashing the login.
        assertThat(history.withSend(NOW).withSend(NOW).allowsAnotherSend(NOW)).isFalse();
        assertThat(history.withSend(NOW).allowsAnotherSend(NOW)).isTrue();
    }

    @Test
    void withSend_neverChangesTheHistoryItWasCalledOn() {
        SendHistory empty = SendHistory.parse(null);

        empty.withSend(NOW).withSend(NOW).withSend(NOW);

        assertThat(empty.allowsAnotherSend(NOW)).isTrue();
    }
}
