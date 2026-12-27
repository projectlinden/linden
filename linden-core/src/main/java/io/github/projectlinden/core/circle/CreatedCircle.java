package io.github.projectlinden.core.circle;

/**
 * The answer to "create this circle": the circle, and whether this call created it – {@code false} when it was the
 * creator's own retry of a circle that already exists.
 *
 * @param circle  the circle as stored
 * @param created {@code true} if this call created it
 */
public record CreatedCircle(Circle circle, boolean created) {
}
