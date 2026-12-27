/** The server refuses bigger sealed packages; a bigger one on this phone didn't come through our server. */
const MAX_SEALED_BYTES = 4096;

/**
 * Opened bytes from a sealed package as a plain JSON object – or `null` for anything else: too big, not UTF-8, not
 * JSON, or JSON that isn't an object. Never throws: another phone wrote these bytes, maybe not our app.
 *
 * Read the result only with `ownField` and copy the values you need into a fresh object – never spread or merge it,
 * so a field like `__proto__` can't reach the app's objects.
 */
export function readSealedObject(bytes: Uint8Array): object | null {
  if (bytes.length > MAX_SEALED_BYTES) {
    return null;
  }
  try {
    const parsed: unknown = JSON.parse(new TextDecoder('utf-8', { fatal: true }).decode(bytes));
    return typeof parsed === 'object' && parsed !== null && !Array.isArray(parsed) ? parsed : null;
  } catch {
    return null;
  }
}

/** One field of the object itself – never one it inherits. `unknown` until the caller has checked it. */
export function ownField(fields: object, key: string): unknown {
  return Object.hasOwn(fields, key) ? (fields as Record<string, unknown>)[key] : undefined;
}

/** A value as the bytes to seal: JSON as UTF-8. */
export function sealedJsonBytes(value: object): Uint8Array {
  return new TextEncoder().encode(JSON.stringify(value));
}
