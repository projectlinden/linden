package io.github.projectlinden.keycloak;

import io.github.projectlinden.core.account.AccountAlreadyExistsException;
import io.github.projectlinden.core.account.AccountProvisioning;
import io.github.projectlinden.core.account.AccountProvisioningUnavailableException;
import io.github.projectlinden.core.account.EmailAddress;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;

/**
 * Creates accounts through Keycloak's Admin API, as the service account {@code accounts}: first its own token
 * (client credentials), then {@code POST …/admin/realms/app/users} with exactly three fields. A new token per
 * account – creating accounts is rare, and nothing to cache means nothing to go stale. Keycloak's answers never travel
 * in our exceptions: they could name the email.
 */
class KeycloakAccountProvisioning implements AccountProvisioning {

    private static final Logger LOGGER = LoggerFactory.getLogger(KeycloakAccountProvisioning.class);

    private final RestClient restClient;
    private final KeycloakAdminSettings settings;

    KeycloakAccountProvisioning(RestClient.Builder builder, KeycloakAdminSettings settings) {
        this.restClient = builder.build();
        this.settings = settings;
    }

    @Override
    public void createAccount(EmailAddress email) {
        try {
            String accessToken = serviceAccountToken();
            restClient.post()
                    .uri(settings.usersUri())
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .contentType(MediaType.APPLICATION_JSON)
                    // Field by field, nothing copied from the request (SEC-002 safeguard 3); the username comes from the email
                    .body(new NewKeycloakUser(email.value()))
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException.Conflict _) {
            throw new AccountAlreadyExistsException();
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            if (status == 401 || status == 403) {
                LOGGER.error("Keycloak refused the service account ({}) – check LINDEN_ACCOUNTS_CLIENT_SECRET and its role", status);
            }
            // Only the status – Keycloak's answer could name the email
            throw new AccountProvisioningUnavailableException(new IllegalStateException("Keycloak answered " + status));
        } catch (RestClientException e) {
            // No connection or no answer in time – the message names only Keycloak's address
            throw new AccountProvisioningUnavailableException(e);
        }
    }

    private String serviceAccountToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        Map<String, Object> answer = restClient.post()
                .uri(settings.tokenUri())
                // The secret in the Authorization header – Spring writes request bodies into the log at DEBUG, never headers
                .headers(headers -> headers.setBasicAuth(settings.clientId(), settings.clientSecret()))
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(new ParameterizedTypeReference<Map<String, Object>>() {
                });
        if (answer == null || !(answer.get("access_token") instanceof String token)) {
            throw new AccountProvisioningUnavailableException(
                    new IllegalStateException("Keycloak's token answer had no access token"));
        }
        return token;
    }
}
