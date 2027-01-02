package io.github.projectlinden.core.storage;

/**
 * Where the sealed photo files lie – object storage. Implemented outside core (the Garage adapter); core only knows
 * this port. Every key comes from {@code StorageKeys}: built from ids the server trusts, never from anything the phone
 * sent (threat model 4). The bytes are sealed on the phone; storage never sees what is inside.
 */
public interface FileStorage {

    /**
     * Stores one file under this key, replacing nothing the caller didn't mean to: callers claim the slot in the
     * database first, so a key is written once.
     *
     * @throws FileStorageUnavailableException storage can't be reached, is too slow or refused the request
     */
    void put(String key, byte[] content);

    /**
     * Reads one file back.
     *
     * @throws FileStorageUnavailableException storage can't be reached, is too slow or refused the request
     */
    byte[] read(String key);
}
