package io.github.projectlinden.core.post;

import io.github.projectlinden.core.storage.FileStorage;
import io.github.projectlinden.core.storage.FileStorageUnavailableException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * The photo files of a glimt: each photo comes as two sealed files, a preview and the full photo (SEC-015 rule 8).
 * The files go to object storage; the database remembers which have arrived.
 */
@Service
public class PostFileService {

    private final PostRepository postRepository;
    private final FileStorage fileStorage;

    public PostFileService(PostRepository postRepository, FileStorage fileStorage) {
        this.postRepository = postRepository;
        this.fileStorage = fileStorage;
    }

    /**
     * Stores one sealed photo file of the caller's own glimt – only its author, only while a member, each slot once
     * (threat model 1, 2). The storage address is built from ids only (threat model 4). When it was the last missing
     * file, the glimt is finished and shows in the feed (threat model 6).
     *
     * <p>All or nothing: the slot is claimed in the database first, then the file is stored; if storage fails, the
     * transaction rolls back and the slot is free again for <i>Try again</i>. The glimt's row stays locked meanwhile,
     * so uploads of one glimt follow each other.
     *
     * @param userId   the caller – always the token's {@code sub}
     * @param position which photo, 1 to the number the glimt declared
     * @param content  the sealed file, 1 byte to {@link PhotoSize#maxBytes()}
     * @throws PhotoTooLargeException          if the file is larger than its size allows – nothing is stored
     * @throws IllegalArgumentException        if the file is empty, or the position is not 1 to the declared count
     * @throws PostNotFoundException           if the glimt doesn't exist, isn't the caller's, or the caller left its circle
     * @throws FileSlotTakenException          if this file has arrived already – it is never overwritten
     * @throws FileStorageUnavailableException if storage can't take it right now – nothing is kept
     */
    @Transactional
    public FileUpload uploadFile(UUID userId, UUID postId, int position, PhotoSize size, byte[] content) {
        if (content.length == 0) {
            throw new IllegalArgumentException("A photo file must not be empty");
        }
        if (content.length > size.maxBytes()) {
            throw new PhotoTooLargeException();
        }
        Post post = postRepository.findOwnPostForUpload(postId, userId).orElseThrow(PostNotFoundException::new);
        if (position < 1 || position > post.getPhotoCount()) {
            throw new IllegalArgumentException(
                    "This glimt has " + post.getPhotoCount() + " photos, the position was " + position);
        }
        if (postRepository.insertFileIfAbsent(postId, position, size.storedName(), content.length) == 0) {
            throw new FileSlotTakenException();
        }

        fileStorage.put(StorageKeys.photo(post.getCircleId(), postId, position, size), content);

        boolean allArrived = postRepository.countFiles(postId) == post.getPhotoCount() * PhotoSize.values().length;
        return new FileUpload(allArrived && postRepository.markFinished(postId) == 1);
    }
}
