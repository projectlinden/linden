package io.github.projectlinden.keycloak;

/**
 * What Keycloak gets for a new account – exactly these three fields. {@link #toString()} hides the email: Spring writes
 * request bodies into the log at DEBUG.
 */
record NewKeycloakUser(String email, boolean enabled, boolean emailVerified) {

    NewKeycloakUser(String email) {
        this(email, true, false);
    }

    @Override
    public String toString() {
        return "NewKeycloakUser[email=hidden, enabled=" + enabled + ", emailVerified=" + emailVerified + "]";
    }
}
