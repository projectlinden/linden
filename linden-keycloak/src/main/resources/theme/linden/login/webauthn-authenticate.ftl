<#--
  The passkey page (UX-003 item 1, ADR-0012 point 7): the first page of every login that comes without an address.
  One line, one button, and "New phone? Use a code instead" – which works with scripts off.
  It never knows the account: no list of passkeys, so the page is the same for everyone (rule E). The challenge
  reaches js/passkey.js only through data- attributes, plainly escaped – no inline script (strict CSP).
  A page with only buttons: built bottom up, the button low, where the thumb is (DESIGN.md § 4).
-->
<#import "template.ftl" as layout>
<@layout.registrationLayout showAnotherWayIfPresent=false pageTitleKey="passkeyPageTitle"; section>
    <#if section = "header">
        ${msg("passkeyTitle")}
    <#elseif section = "form">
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
        <div id="passkey-ways">
            <div class="klon-buttons">
                <button type="button" id="passkey-log-in" class="klon-button klon-button-main" autofocus>
                    <#if message?has_content>${msg("passkeyTryAgain")}<#else>${msg("passkeyLogIn")}</#if>
                </button>
            </div>
            <form class="klon-inline" action="${url.loginAction}" method="post">
                <span class="klon-text">${msg("passkeyNewPhone")}</span>
                <button type="submit" name="action" value="code" class="klon-link">${msg("passkeyUseCode")}</button>
            </form>
        </div>
        <#-- A browser without fingerprint or face: passkey.js swaps the two – the code becomes the main way in. -->
        <form id="passkey-unsupported" class="klon-buttons" action="${url.loginAction}" method="post" hidden>
            <p class="klon-note" role="alert">${msg("passkeyUnsupported")}</p>
            <button type="submit" name="action" value="code" class="klon-button klon-button-main">${msg("passkeyUseCode")}</button>
        </form>
        <#-- Our own file, never inline script: a strict Content-Security-Policy can allow it by origin alone. -->
        <script src="${url.resourcesPath}/js/passkey.js" defer></script>
    </#if>
</@layout.registrationLayout>
