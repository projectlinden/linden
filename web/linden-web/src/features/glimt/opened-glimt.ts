/**
 * Which long glimt the person has opened with *Show more* – kept in memory only, so an opened glimt stays open while
 * the app is open (switching filters, scrolling far away and back), and everything starts folded again next time
 * (UX-024 item 9). Only ids, never any content.
 */
const openedIds = new Set<string>();

export function isGlimtOpened(postId: string): boolean {
  return openedIds.has(postId);
}

export function rememberGlimtOpened(postId: string, opened: boolean): void {
  if (opened) {
    openedIds.add(postId);
  } else {
    openedIds.delete(postId);
  }
}
