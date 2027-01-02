/**
 * The one glimt draft this tab keeps after *Keep your draft?* – in memory only: gone when the tab closes, never on the
 * phone's storage (SEC-015 – until the real lock, nothing written is kept between visits; UX-011's *Didn't send* comes
 * later). Which kreds it was for is kept with it.
 */
let draft: { readonly circleId: string; readonly text: string } | null = null;

export function keepDraft(circleId: string, text: string): void {
  draft = { circleId, text };
}

export function takeDraft(): { readonly circleId: string; readonly text: string } | null {
  const kept = draft;
  draft = null;
  return kept;
}
