/*
 * Create a passkey (UX-003 item 7): asks the phone to save a passkey for Klön and posts its answer.
 *
 * Keycloak checks the answer – this file only carries it. It reads Keycloak's settings from the form's data-
 * attributes (never from inline script) and posts only to its own form. A closed phone prompt just leaves the page as
 * it was; any other failure posts only the error's name, so Keycloak shows its "didn't work" page with our one text.
 *
 * The passkey's label is filled in here, never asked (Keycloak's own script opens a prompt): only coarse words from a
 * fixed list – "Safari on an iPhone", "Chrome on an Android phone", "Firefox on a computer", otherwise "A phone or
 * computer". The browser's identification text is only tested against patterns; it never goes into the label.
 *
 * Our own copy, not Keycloak's webauthnRegister.js: that one needs an inline import map, which a strict CSP
 * (script-src 'self') would block.
 */
(function () {
  "use strict";

  var form = document.getElementById("register");
  var button = document.getElementById("passkey-create");
  if (!form || !button) {
    return;
  }

  var BROWSERS = [
    { pattern: /EdgA?\/|EdgiOS\//, name: "Edge" },
    { pattern: /SamsungBrowser\//, name: "Samsung Internet" },
    { pattern: /Firefox\/|FxiOS\//, name: "Firefox" },
    { pattern: /Chrome\/|CriOS\//, name: "Chrome" },
    { pattern: /Safari\//, name: "Safari" }
  ];

  function coarseLabel(settings) {
    var agent = navigator.userAgent || "";
    var device = /iPhone|iPod/.test(agent) ? settings.labelIphone
      : /Android/.test(agent) ? settings.labelAndroid
      : /Windows|Macintosh|Linux|CrOS/.test(agent) ? settings.labelComputer
      : null;
    var browser = null;
    for (var i = 0; i < BROWSERS.length && browser === null; i++) {
      if (BROWSERS[i].pattern.test(agent)) {
        browser = BROWSERS[i].name;
      }
    }
    return device && browser ? browser + " " + settings.labelOn + " " + device : settings.labelFallback;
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

  function given(value) {
    return value && value !== "not specified";
  }

  function creationSettings(settings) {
    var algorithms = settings.signatureAlgorithms ? settings.signatureAlgorithms.split(",") : ["-7"];
    var publicKey = {
      challenge: bytesFromBase64Url(settings.challenge),
      rp: { id: settings.rpId, name: settings.rpName },
      user: {
        id: bytesFromBase64Url(settings.userId),
        name: settings.userName,
        displayName: settings.userName
      },
      pubKeyCredParams: algorithms.map(function (algorithm) {
        return { type: "public-key", alg: Number(algorithm) };
      })
    };
    if (given(settings.attestation)) {
      publicKey.attestation = settings.attestation;
    }
    var selection = {};
    if (given(settings.authenticatorAttachment)) {
      selection.authenticatorAttachment = settings.authenticatorAttachment;
    }
    if (given(settings.residentKey)) {
      selection.residentKey = settings.residentKey;
      selection.requireResidentKey = settings.residentKey === "required";
    } else if (given(settings.requireResidentKey)) {
      selection.requireResidentKey = settings.requireResidentKey === "Yes";
      selection.residentKey = selection.requireResidentKey ? "required" : "discouraged";
    }
    if (given(settings.userVerification)) {
      selection.userVerification = settings.userVerification;
    }
    publicKey.authenticatorSelection = selection;
    var timeoutSeconds = Number(settings.timeout);
    if (timeoutSeconds > 0) {
      publicKey.timeout = timeoutSeconds * 1000;
    }
    if (settings.excludeCredentialIds) {
      publicKey.excludeCredentials = settings.excludeCredentialIds.split(",").map(function (id) {
        return { type: "public-key", id: bytesFromBase64Url(id) };
      }); // a passkey this phone already holds for Klön is not made twice
    }
    return publicKey;
  }

  function postFailure(error) {
    fill("error", error && error.name ? error.name : "Error"); // only the name – never the browser's message
    form.submit();
  }

  // The person closed the phone's prompt (or let it time out): stay on this page, no note (UX-003 item 7).
  function cancelledOnThePhone(error) {
    return Boolean(error) && (error.name === "NotAllowedError" || error.name === "AbortError");
  }

  button.addEventListener("click", function () {
    button.disabled = true; // one prompt at a time
    var settings = form.dataset;
    if (!window.PublicKeyCredential || !navigator.credentials) {
      postFailure({ name: "WebAuthnUnsupportedBrowser" });
      return;
    }
    var asked;
    try {
      asked = navigator.credentials.create({ publicKey: creationSettings(settings) });
    } catch (error) {
      postFailure(error);
      return;
    }
    asked.then(function (credential) {
      fill("clientDataJSON", base64UrlFromBytes(credential.response.clientDataJSON));
      fill("attestationObject", base64UrlFromBytes(credential.response.attestationObject));
      fill("publicKeyCredentialId", base64UrlFromBytes(credential.rawId));
      if (typeof credential.response.getTransports === "function") {
        fill("transports", (credential.response.getTransports() || []).join(","));
      }
      if (credential.authenticatorAttachment) {
        fill("authenticatorAttachment", credential.authenticatorAttachment);
      }
      fill("authenticatorLabel", coarseLabel(settings));
      form.submit();
    }, function (error) {
      if (cancelledOnThePhone(error)) {
        button.disabled = false;
        return;
      }
      postFailure(error);
    });
  });
})();
