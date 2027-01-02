package io.github.projectlinden.garage;

import io.github.projectlinden.core.storage.FileStorage;
import io.github.projectlinden.core.storage.FileStorageUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * {@link FileStorage} in Garage's one bucket. Only bytes go in – no file name, no content type from the phone (threat
 * model 3): every object is stored as plain bytes. Failures become {@link FileStorageUnavailableException}; the log
 * names the reason, never a key's content or any bytes.
 */
class GarageFileStorage implements FileStorage {

    private static final Logger LOGGER = LoggerFactory.getLogger(GarageFileStorage.class);
    private static final String BYTES_ONLY = "application/octet-stream";

    private final S3Client s3;
    private final String bucket;

    GarageFileStorage(S3Client s3, String bucket) {
        this.s3 = s3;
        this.bucket = bucket;
    }

    @Override
    public void put(String key, byte[] content) {
        try {
            s3.putObject(request -> request.bucket(bucket).key(key).contentType(BYTES_ONLY),
                    RequestBody.fromBytes(content));
        } catch (SdkException e) {
            throw unavailable("store", e);
        }
    }

    @Override
    public byte[] read(String key) {
        try {
            return s3.getObjectAsBytes(request -> request.bucket(bucket).key(key)).asByteArray();
        } catch (SdkException e) {
            throw unavailable("read", e);
        }
    }

    private FileStorageUnavailableException unavailable(String action, SdkException e) {
        if (e instanceof S3Exception refused && (refused.statusCode() == 401 || refused.statusCode() == 403)) {
            LOGGER.error("Garage refused to {} a file ({}) – check LINDEN_STORAGE_ACCESS_KEY_ID, "
                    + "LINDEN_STORAGE_SECRET_ACCESS_KEY and the key's access to the bucket", action, refused.statusCode());
        } else {
            LOGGER.warn("Garage couldn't {} a file: {}", action, e.getClass().getSimpleName());
        }
        return new FileStorageUnavailableException("Garage couldn't " + action + " a file", e);
    }
}
