/**
 * Bytes ↔ Base64 – how the API sends sealed bytes inside JSON (Jackson writes `byte[]` as standard Base64).
 * Written by hand: `Uint8Array.toBase64()` is too new for older phones.
 */
export function bytesToBase64(bytes: Uint8Array): string {
  let binary = '';
  for (const byte of bytes) {
    binary += String.fromCharCode(byte);
  }
  return btoa(binary);
}

/** Base64 from the API back to bytes. Throws on text that isn't Base64 – the caller treats that like a damaged payload. */
export function base64ToBytes(base64: string): Uint8Array {
  const binary = atob(base64);
  const bytes = new Uint8Array(binary.length);
  for (let index = 0; index < binary.length; index += 1) {
    bytes[index] = binary.charCodeAt(index);
  }
  return bytes;
}
