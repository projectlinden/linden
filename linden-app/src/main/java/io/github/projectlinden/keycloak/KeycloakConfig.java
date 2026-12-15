package io.github.projectlinden.keycloak;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;

/**
 * Wires the Keycloak adapter – with a timeout on every call (ENGINEERING.md § 7, SEC-002 safeguard 6).
 */
@Configuration
@EnableConfigurationProperties(KeycloakAdminSettings.class)
class KeycloakConfig {

    @Bean
    KeycloakAccountProvisioning keycloakAccountProvisioning(KeycloakAdminSettings settings) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(settings.connectTimeout()).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(settings.readTimeout());
        return new KeycloakAccountProvisioning(RestClient.builder().requestFactory(requestFactory), settings);
    }
}
