/** The longest name, in characters as a person sees them (an emoji counts as one). */
export const MAX_NAME_LENGTH = 40;

const ZERO_WIDTH_JOINER = '\u200D';

/** Any run of whitespace – spaces, tabs, line breaks, the no-break space and the other Unicode spaces. */
const WHITESPACE = /\s+/gu;

/**
 * Characters that show nothing: control characters (`Cc`) and format characters (`Cf`) – among them the ones that
 * reverse the text direction (U+202A–202E, U+2066–2069) and the zero-width spaces. The zero-width joiner is the one
 * format character kept: it holds emoji like 👨‍👩‍👧 together.
 */
const INVISIBLE = /(?!\u200D)[\p{Cc}\p{Cf}]/gu;

const graphemes = new Intl.Segmenter(undefined, { granularity: 'grapheme' });

/**
 * Cleans a name typed by a person – a kreds name, *Your name*, a nickname – before it is sealed, and again on the
 * phone that reads it (another phone wrote it, maybe not our app). Returns `null` when nothing visible is left.
 */
export function cleanName(typed: string): string | null {
  const cleaned = typed
    .normalize('NFC')
    .replace(WHITESPACE, ' ')
    .replace(INVISIBLE, '')
    .replace(WHITESPACE, ' ')
    .trim();

  if (cleaned.replaceAll(ZERO_WIDTH_JOINER, '').trim() === '') {
    return null;
  }
  return firstGraphemes(cleaned, MAX_NAME_LENGTH).trim();
}

/** How many characters a person sees in the text – an emoji like 👨‍👩‍👧 counts as one. For the counter under a field. */
export function visibleLength(text: string): number {
  return [...graphemes.segment(text)].length;
}

/** The text cut to at most `count` characters as a person sees them – never in the middle of an emoji. */
/** The first `count` characters as a person sees them – an emoji stays whole. */
export function firstGraphemes(text: string, count: number): string {
  let kept = '';
  let seen = 0;
  for (const { segment } of graphemes.segment(text)) {
    if (seen === count) {
      break;
    }
    kept += segment;
    seen += 1;
  }
  return kept;
}
