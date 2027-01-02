/**
 * The email as *You* shows it – *e…@gmail.com*: the first character, then the domain. Enough to recognise which
 * account it is, not the whole address on a screen someone may look at over your shoulder (UX-011).
 */
export function shortEmail(email: string): string {
  const at = email.lastIndexOf('@');
  if (at < 1) {
    return '…';
  }
  return `${Array.from(email)[0] ?? ''}…${email.slice(at)}`;
}
