package io.github.projectlinden.garage;

import io.github.projectlinden.core.post.PhotoSize;
import io.github.projectlinden.core.post.StorageKeys;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;
import software.amazon.awssdk.services.s3.S3Client;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Random;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Garage adapter against a real Garage – the one check that the S3 library really talks to it (path-style
 * addresses, region, checksums). Set up like docs/local-setup.md's one-time setup; same image as docker-compose.yml.
 */
class GarageStorageIT {

    private static final Path COMPOSE_FILE = Path.of("../docker-compose.yml");
    private static final Path GARAGE_CONFIG = Path.of("../garage/garage.toml");
    private static final String BUCKET = "linden-media";

    private static GenericContainer<?> garage;
    private static S3Client s3;
    private static GarageFileStorage storage;

    @BeforeAll
    static void startGarage() throws IOException, InterruptedException {
        garage = new GenericContainer<>(DockerImageName.parse(imageFromCompose("dxflrs/garage:")))
                .withEnv("GARAGE_RPC_SECRET", "0".repeat(64))
                .withEnv("GARAGE_ADMIN_TOKEN", "fake-admin-token-000")
                .withEnv("GARAGE_METRICS_TOKEN", "fake-metrics-token-000")
                .withCopyFileToContainer(MountableFile.forHostPath(GARAGE_CONFIG), "/etc/garage.toml")
                .withExposedPorts(3900, 3903)
                // Before the layout is applied Garage reports itself unhealthy (503) – but it answers
                .waitingFor(Wait.forHttp("/health").forPort(3903).forStatusCodeMatching(code -> code == 200 || code == 503));
        garage.start();

        String nodeId = firstMatch("(?m)^([0-9a-f]{16})\\s", garageCommand("status"));
        garageCommand("layout", "assign", "-z", "dc1", "-c", "1G", nodeId);
        garageCommand("layout", "apply", "--version", "1");
        garageCommand("bucket", "create", BUCKET);
        String key = garageCommand("key", "create", "linden-app");
        garageCommand("bucket", "allow", "--read", "--write", "--owner", BUCKET, "--key", "linden-app");

        GarageSettings settings = new GarageSettings(
                URI.create("http://" + garage.getHost() + ":" + garage.getMappedPort(3900)), "garage", BUCKET,
                firstMatch("Key ID:\\s+(\\S+)", key), firstMatch("Secret key:\\s+(\\S+)", key), Duration.ofSeconds(10));
        s3 = GarageConfig.s3ClientFor(settings);
        storage = new GarageFileStorage(s3, BUCKET);
    }

    @AfterAll
    static void stopGarage() {
        if (s3 != null) {
            s3.close();
        }
        if (garage != null) {
            garage.stop();
        }
    }

    @Test
    void put_thenGet_returnsTheSameBytes() {
        // given – a sealed preview's bytes under an address built like the app builds it
        byte[] sealed = new byte[70_000];
        new Random(7).nextBytes(sealed);
        String key = StorageKeys.photo(UUID.randomUUID(), UUID.randomUUID(), 1, PhotoSize.PREVIEW);

        // when
        storage.put(key, sealed);

        // then
        assertThat(storage.read(key)).isEqualTo(sealed);
    }

    private static String garageCommand(String... arguments) throws IOException, InterruptedException {
        String[] command = new String[arguments.length + 1];
        command[0] = "/garage";
        System.arraycopy(arguments, 0, command, 1, arguments.length);
        ExecResult result = garage.execInContainer(command);
        assertThat(result.getExitCode()).as("garage %s: %s", String.join(" ", arguments), result.getStderr()).isZero();
        return result.getStdout();
    }

    private static String firstMatch(String regex, String text) {
        Matcher matcher = Pattern.compile(regex).matcher(text);
        assertThat(matcher.find()).as("%s in:%n%s", regex, text).isTrue();
        return matcher.group(1);
    }

    private static String imageFromCompose(String imagePrefix) throws IOException {
        for (String line : Files.readAllLines(COMPOSE_FILE)) {
            String trimmed = line.strip();
            if (trimmed.startsWith("image: " + imagePrefix)) {
                return trimmed.substring("image: ".length());
            }
        }
        throw new AssertionError("docker-compose.yml names no " + imagePrefix + " image");
    }
}
