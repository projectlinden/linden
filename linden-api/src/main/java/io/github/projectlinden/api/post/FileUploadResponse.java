package io.github.projectlinden.api.post;

/**
 * The answer to a photo upload.
 *
 * @param glimtFinished whether this was the glimt's last missing file – it now shows in the feed
 */
record FileUploadResponse(boolean glimtFinished) {
}
