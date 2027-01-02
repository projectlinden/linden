package io.github.projectlinden.garage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

/**
 * Wires the Garage adapter – with a time limit on every call (ENGINEERING.md § 7).
 */
@Configuration
@EnableConfigurationProperties(GarageSettings.class)
class GarageConfig {

    private static final Logger LOGGER = LoggerFactory.getLogger(GarageConfig.class);

    @Bean(destroyMethod = "close")
    S3Client garageS3Client(GarageSettings settings) {
        return s3ClientFor(settings);
    }

    @Bean
    GarageFileStorage garageFileStorage(S3Client garageS3Client, GarageSettings settings) {
        return new GarageFileStorage(garageS3Client, settings.bucket());
    }

    /**
     * Garage speaks S3 at one address, with the bucket in the path (not in the host name), and checks checksums only
     * where S3 requires them – the SDK's newer default checksums are AWS-specific.
     */
    static S3Client s3ClientFor(GarageSettings settings) {
        return S3Client.builder()
                .endpointOverride(settings.endpoint())
                .region(Region.of(settings.region()))
                .forcePathStyle(true)
                .credentialsProvider(keysFrom(settings))
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                .overrideConfiguration(timeouts -> timeouts.apiCallTimeout(settings.callTimeout()))
                .build();
    }

    /**
     * Read when the first call is made, not at start-up – like the Keycloak secret, the app starts without them (a
     * missing key fails that call, and {@code GarageFileStorage} logs what to check).
     */
    private static AwsCredentialsProvider keysFrom(GarageSettings settings) {
        return () -> {
            if (settings.accessKeyId().isBlank() || settings.secretAccessKey().isBlank()) {
                LOGGER.error("Garage's key is not set – set LINDEN_STORAGE_ACCESS_KEY_ID and "
                        + "LINDEN_STORAGE_SECRET_ACCESS_KEY (docs/local-setup.md)");
                throw SdkClientException.create("Garage's key is not set");
            }
            return AwsBasicCredentials.create(settings.accessKeyId(), settings.secretAccessKey());
        };
    }
}
