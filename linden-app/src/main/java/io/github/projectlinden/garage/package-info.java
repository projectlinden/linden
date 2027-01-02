/**
 * The Garage adapter – the only code that talks to object storage, through the S3 protocol (AWS SDK for Java, pointed
 * at our own Garage; no data goes to Amazon). Everything else reaches it through {@code FileStorage}.
 */
@NullMarked
package io.github.projectlinden.garage;

import org.jspecify.annotations.NullMarked;
