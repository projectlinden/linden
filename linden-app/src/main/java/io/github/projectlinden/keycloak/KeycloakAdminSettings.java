package io.github.projectlinden.keycloak;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;

/**
 * How the API reaches Keycloak's Admin API ({@code linden.keycloak.*}). {@link #toString()} hides the secret.
 *
 * @param issuer         the realm's address, e.g. {@code http://localhost:8180/realms/app} – the same as the login's
 * @param clientId       the service account's client – {@code accounts}
 * @param clientSecret   its secret, only from the environment
 * @param connectTimeout how long to wait for a connection
 * @param readTimeout    how long to wait for an answer
 */
@ConfigurationProperties("linden.keycloak")
public record KeycloakAdminSettings(URI issuer, String clientId, String clientSecret,
                                    Duration connectTimeout, Duration readTimeout) {

    URI tokenUri() {
        return URI.create(issuer + "/protocol/openid-connect/token");
    }

    /**
     * {@code …/realms/app} → {@code …/admin/realms/app/users}
     */
    URI usersUri() {
        String address = issuer.toString();
        int realms = address.lastIndexOf("/realms/");
        return URI.create(address.substring(0, realms) + "/admin" + address.substring(realms) + "/users");
    }

    @Override
    public String toString() {
        return "KeycloakAdminSettings[issuer=" + issuer + ", clientId=" + clientId + ", clientSecret=hidden]";
    }
}
