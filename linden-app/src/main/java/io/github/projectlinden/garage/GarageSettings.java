package io.github.projectlinden.garage;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;

/**
 * How the API reaches Garage ({@code linden.storage.*}). {@link #toString()} hides the secret.
 *
 * @param endpoint        Garage's S3 address, e.g. {@code http://localhost:3900}
 * @param region          the region Garage is set up with – {@code garage} (garage/garage.toml)
 * @param bucket          the one bucket for the app's files – {@code linden-media}
 * @param accessKeyId     the app's key id, only from the environment
 * @param secretAccessKey the app's secret, only from the environment
 * @param callTimeout     how long one call may take in all – a hanging Garage never hangs an upload
 */
@ConfigurationProperties("linden.storage")
public record GarageSettings(URI endpoint, String region, String bucket, String accessKeyId, String secretAccessKey,
                             Duration callTimeout) {

    @Override
    public String toString() {
        return "GarageSettings[endpoint=" + endpoint + ", region=" + region + ", bucket=" + bucket
                + ", accessKeyId=" + accessKeyId + ", secretAccessKey=hidden]";
    }
}
