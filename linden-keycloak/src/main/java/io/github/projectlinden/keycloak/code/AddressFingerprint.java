package io.github.projectlinden.keycloak.code;

import java.util.Base64;
import java.util.Locale;

/**
 * The key the send counter uses instead of the address itself – so no address ever sits in Keycloak's cache.
 */
public final class AddressFingerprint {

    /**
     * Keeps addresses apart from codes: the same text gives a different fingerprint here.
     */
    private static final String PURPOSE = "address:";

    private AddressFingerprint() {
    }

    public static String of(String typedAddress, KeyedHash keyedHash) {
        String sameForEveryWayOfTyping = typedAddress.strip().toLowerCase(Locale.ROOT);
        byte[] hash = keyedHash.hash(PURPOSE + sameForEveryWayOfTyping);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
    }
}

