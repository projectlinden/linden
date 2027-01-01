package io.github.projectlinden.core.post;

import java.util.UUID;

/**
 * Where a file lies in object storage – <b>the one place</b> these addresses are built (threat model 4). Built only
 * from ids the server trusts and fixed words; nothing the phone sent (names, types, paths) can ever reach an address.
 */
public final class StorageKeys {

    private StorageKeys() {
    }

    /**
     * The address of one photo file, e.g. {@code circles/<circle id>/posts/<post id>/1-preview}.
     *
     * <p>The files-to-delete query in {@code FileToDeleteRepository} builds the same address in SQL; if the two ever
     * drift apart, {@code CircleServiceIT.leaveCircle_asLastMember_putsEveryFileOfTheCircleOnTheDeleteList} turns red.
     *
     * @throws IllegalArgumentException if the position is not 1 to {@link Post#MAX_PHOTOS}
     */
    public static String photo(UUID circleId, UUID postId, int position, PhotoSize size) {
        if (position < 1 || position > Post.MAX_PHOTOS) {
            throw new IllegalArgumentException("A photo position is 1 to " + Post.MAX_PHOTOS + ", was " + position);
        }
        return "circles/" + circleId + "/posts/" + postId + "/" + position + "-" + size.storedName();
    }
}
