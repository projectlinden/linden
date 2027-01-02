/** Line breaks kept as the person typed them – one kind, `\n`. */
const LINE_BREAKS = /\r\n?/gu;

/**
 * Characters that show nothing: control characters (`Cc`) and format characters (`Cf`) – among them the ones that
 * reverse the text direction (U+202A–202E, U+2066–2069) and the zero-width spaces. Kept: the line break, and the
 * zero-width joiner that holds emoji like 👨‍👩‍👧 together.
 */
const INVISIBLE = /(?![\n\u200D])[\p{Cc}\p{Cf}]/gu;

/**
 * Cleans a longer text a person wrote – a glimt – before it is sealed, and again on the phone that reads it (another
 * phone wrote it, maybe not our app). Unlike a name it keeps its line breaks; only the ends are trimmed. Returns
 * `null` when nothing visible is left.
 */
export function cleanText(typed: string): string | null {
  const cleaned = typed.normalize('NFC').replace(LINE_BREAKS, '\n').replace(INVISIBLE, '').trim();
  return cleaned.replaceAll('\u200D', '').trim() === '' ? null : cleaned;
}
