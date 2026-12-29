<#--
  The passkey page (UX-003 item 1, ADR-0012 point 7): the first page of every login that comes without an address.
  The lockup alone in the free space; low, where the thumb is: one quiet line, the amber note after a failure, then
  Log in and the quiet link "Doesn't work? Get a code by email" (UX-003, 2026-12-28). The link works with scripts off.
  It never knows the account: no list of passkeys, so the page is the same for everyone (rule E). The challenge
  reaches js/passkey.js only through data- attributes, plainly escaped – no inline script (strict CSP).
  The page shows the note itself (displayMessage=false below), so it sits between the line and the buttons.
-->
<#import "template.ftl" as layout>
<@layout.registrationLayout displayMessage=false showAnotherWayIfPresent=false pageTitleKey="passkeyPageTitle"; section>
    <#if section = "form">
    <#-- The line, low: in a browser without fingerprint or face passkey.js swaps it for the code's line. -->
        <h1 class="klon-line">
            <span id="passkey-line">${msg("passkeyTitle")}</span>
            <span id="passkey-line-unsupported" hidden>${msg("passkeyTitleUnsupported")}</span>
        </h1>
    <#--
      Only a real failure gets the note, and always our one text (rule E). Keycloak also sends info messages here –
      e.g. "Please re-authenticate to continue" after prompt=login – which are neither a failure nor ours.
    -->
        <#assign failed = message?has_content && message.type == "error">
        <#if failed>
            <p class="klon-note" role="alert">${msg("passkeyFailed")}</p>
        </#if>
    <#-- What the phone answers goes into this form; passkey.js posts it. Never a list of passkeys here. -->
        <form id="webauth" action="${url.loginAction}" method="post"
              data-challenge="${challenge}" data-rp-id="${rpId}"
              data-user-verification="${userVerification}" data-timeout="${createTimeout?c}">
            <input type="hidden" name="action" value="passkey"/>
            <input type="hidden" name="clientDataJSON"/>
            <input type="hidden" name="authenticatorData"/>
            <input type="hidden" name="signature"/>
            <input type="hidden" name="credentialId"/>
            <input type="hidden" name="userHandle"/>
            <input type="hidden" name="error"/>
        </form>
        <div id="passkey-ways" class="klon-buttons">
            <button type="button" id="passkey-log-in" class="klon-button klon-button-main" autofocus>
                <#if failed>${msg("passkeyTryAgain")}<#else>${msg("passkeyLogIn")}</#if>
            </button>
            <#-- The quiet way to the email code, always visible (UX-003, 2026-12-28) – a plain form, works without script. -->
            <form class="klon-buttons" action="${url.loginAction}" method="post">
                <button type="submit" name="action" value="code" class="klon-link">${msg("passkeyGetCode")}</button>
            </form>
        </div>
    <#-- A browser without fingerprint or face: passkey.js swaps the two – the code becomes the main way in. -->
        <form id="passkey-unsupported" class="klon-buttons" action="${url.loginAction}" method="post" hidden>
            <p class="klon-note" role="alert">${msg("passkeyUnsupported")}</p>
            <button type="submit" name="action" value="code"
                    class="klon-button klon-button-main">${msg("passkeyUseCode")}</button>
        </form>
    <#-- Our own file, never inline script: a strict Content-Security-Policy can allow it by origin alone. -->
        <script src="${url.resourcesPath}/js/passkey.js" defer></script>
    </#if>
</@layout.registrationLayout>
