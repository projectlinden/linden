package io.github.projectlinden.keycloak.code;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * When codes were sent to one address – stored as epoch seconds, "1766397600,1766397660".
 */
public final class SendHistory {

    public static final int MAX_SENDS = 3;
    public static final Duration WINDOW = Duration.ofHours(1);

    private final List<Instant> sends;

    private SendHistory(List<Instant> sends) {
        this.sends = List.copyOf(sends);
    }

    /**
     * Never throws: a broken entry is skipped, so a bad cache value can't stop a login.
     */
    public static SendHistory parse(String stored) {
        List<Instant> sends = new ArrayList<>();
        if (stored != null) {
            for (String part : stored.split(",")) {
                try {
                    sends.add(Instant.ofEpochSecond(Long.parseLong(part.strip())));
                } catch (NumberFormatException notATime) {
                    // skip it
                }
            }
        }
        return new SendHistory(sends);
    }

    public boolean allowsAnotherSend(Instant now) {
        Instant windowStart = now.minus(WINDOW);
        long recentSends = sends.stream().filter(sentAt -> sentAt.isAfter(windowStart)).count();
        return recentSends < MAX_SENDS;
    }

    /**
     * A new history with this send added and sends older than the window dropped.
     */
    public SendHistory withSend(Instant sentAt) {
        Instant windowStart = sentAt.minus(WINDOW);
        List<Instant> kept = new ArrayList<>();
        for (Instant earlier : sends) {
            if (earlier.isAfter(windowStart)) {
                kept.add(earlier);
            }
        }
        kept.add(sentAt);
        return new SendHistory(kept);
    }

    public String stored() {
        return sends.stream().map(sentAt -> String.valueOf(sentAt.getEpochSecond())).collect(Collectors.joining(","));
    }
}
