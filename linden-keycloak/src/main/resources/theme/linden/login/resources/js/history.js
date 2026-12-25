/*
 * After a form post the address bar shows the post's address, so Reload or Back would ask "send the form again?" –
 * a confusing question, and a resent "Send me a code" would send another code. Keycloak fixes that with an inline
 * script, which our strict Content-Security-Policy blocks; this file does the same from Keycloak's own address:
 * it puts the current step's address – without the one-time session code – into the address bar.
 *
 * It changes only the address bar. It sends nothing, and it never touches the page.
 */
(function () {
  "use strict";

  if (typeof history.replaceState !== "function" || location.pathname.indexOf("/login-actions/") === -1) {
    return; // only pages that answer a form post, as Keycloak does
  }

  var form = document.querySelector('form[action*="/login-actions/"]');
  if (!form) {
    return;
  }

  var stepAddress = new URL(form.getAttribute("action"), location.href);
  if (stepAddress.origin !== location.origin) {
    return; // never put another site's address into the address bar
  }
  stepAddress.searchParams.delete("session_code"); // used once – a reload asks Keycloak for the current step instead
  history.replaceState(null, "", stepAddress.pathname + stepAddress.search);
})();
