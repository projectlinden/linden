/*
 * The passkey page (UX-003 item 1, ADR-0012 point 7): asks the phone for its passkey and posts the answer.
 *
 * Keycloak checks the answer – this file only carries it. It reads the challenge from the form's data- attributes
 * (never from inline script), always asks for any passkey the phone holds (no list – the page never knows the
 * account, rule E), and posts only to its own form. Cancelling on the phone posts just the error's name, so Keycloak
 * shows the page again without a word.
 *
 * Our own copy, not Keycloak's webauthnAuthenticate.js: that one needs an inline import map, which a strict CSP
 * (script-src 'self') would block.
 */
(function () {
  "use strict";

  var form = document.getElementById("webauth");
  var button = document.getElementById("passkey-log-in");
  if (!form || !button) {
    return;
  }

  if (!window.PublicKeyCredential || !navigator.credentials) {
    // No fingerprint or face in this browser: the code becomes the main way in (UX-003, 2026-12-24).
    var line = document.getElementById("passkey-line");
    var lineUnsupported = document.getElementById("passkey-line-unsupported");
    var ways = document.getElementById("passkey-ways");
    var unsupported = document.getElementById("passkey-unsupported");
    if (line && lineUnsupported && ways && unsupported) {
      line.hidden = true;
      lineUnsupported.hidden = false;
      ways.hidden = true;
      unsupported.hidden = false;
    }
    return;
  }

  function bytesFromBase64Url(text) {
    var base64 = text.replace(/-/g, "+").replace(/_/g, "/");
    var binary = atob(base64 + "===".slice((base64.length + 3) % 4));
    var bytes = new Uint8Array(binary.length);
    for (var i = 0; i < binary.length; i++) {
      bytes[i] = binary.charCodeAt(i);
    }
    return bytes;
  }

  function base64UrlFromBytes(buffer) {
    var bytes = new Uint8Array(buffer);
    var binary = "";
    for (var i = 0; i < bytes.length; i++) {
      binary += String.fromCharCode(bytes[i]);
    }
    return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
  }

  function fill(name, value) {
    form.elements.namedItem(name).value = value;
  }

  function askThePhone() {
    var settings = form.dataset;
    var publicKey = {
      challenge: bytesFromBase64Url(settings.challenge),
      rpId: settings.rpId,
      allowCredentials: [] // any passkey the phone holds – the page never names an account (rule E)
    };
    var timeoutSeconds = Number(settings.timeout);
    if (timeoutSeconds > 0) {
      publicKey.timeout = timeoutSeconds * 1000;
    }
    if (settings.userVerification && settings.userVerification !== "not specified") {
      publicKey.userVerification = settings.userVerification;
    }
    return navigator.credentials.get({ publicKey: publicKey });
  }

  button.addEventListener("click", function () {
    button.disabled = true; // one prompt at a time
    askThePhone().then(function (credential) {
      fill("credentialId", credential.id);
      fill("clientDataJSON", base64UrlFromBytes(credential.response.clientDataJSON));
      fill("authenticatorData", base64UrlFromBytes(credential.response.authenticatorData));
      fill("signature", base64UrlFromBytes(credential.response.signature));
      if (credential.response.userHandle) {
        fill("userHandle", base64UrlFromBytes(credential.response.userHandle));
      }
      form.submit();
    }, function (error) {
      fill("error", error && error.name ? error.name : "Error"); // only the name – never the browser's message
      form.submit();
    });
  });
})();
