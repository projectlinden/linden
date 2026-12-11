/**
 * Sends the browser to `action` with a POST: the fields travel in the request body – never in an address, so never in
 * the browser history or an access log (the logout's ID token – security chat, 2026-12-09). The CSP's `form-action`
 * must allow the target (build/csp.ts).
 */
export function leaveWithPost(action: string, fields: Readonly<Record<string, string>>): void {
  const form = document.createElement('form');
  form.method = 'post';
  form.action = action;
  form.hidden = true;
  for (const [name, value] of Object.entries(fields)) {
    const input = document.createElement('input');
    input.type = 'hidden';
    input.name = name;
    input.value = value;
    form.append(input);
  }
  document.body.append(form);
  form.submit();
}
