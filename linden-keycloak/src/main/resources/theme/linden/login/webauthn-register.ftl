<#--
  Create a passkey (UX-003 item 7): Keycloak's own step – the app asks for it with kc_action after a code login, or in
  Settings. A page with only buttons, like the passkey page: the lockup alone, the words and buttons low (2026-12-25). Continue is one tap because browsers only show the phone's prompt
  after a tap. Cancel always – the page is only reached from the app (Keycloak sends the person back with
  kc_action_status=cancelled).
  Keycloak checks what the phone answers; js/passkey-create.js only carries it. Every setting reaches the script
  through data- attributes, plainly escaped – no inline script (strict CSP). The passkey's label is filled by the
  script with coarse words ("Safari on an iPhone"), never asked and never the browser's full identification text.
-->
<#import "template.ftl" as layout>
<@layout.registrationLayout showAnotherWayIfPresent=false pageTitleKey="passkeyCreatePageTitle"; section>
    <#if section = "form">
        <div class="klon-words">
            <h1 class="klon-line">${msg("passkeyCreateTitle")}</h1>
            <p class="klon-text">${msg("passkeyCreateLine")}</p>
        </div>
        <#-- What the phone answers goes into this form; passkey-create.js posts it. -->
        <form id="register" action="${url.loginAction}" method="post"
              data-challenge="${challenge}" data-user-id="${userid}" data-user-name="${username}"
              data-rp-id="${rpId}" data-rp-name="${rpEntityName}"
              data-signature-algorithms="<#list signatureAlgorithms as algorithm>${algorithm?c}<#sep>,</#list>"
              data-attestation="${attestationConveyancePreference}"
              data-authenticator-attachment="${authenticatorAttachment}"
              data-resident-key="${(residentKey)!'not specified'}" data-require-resident-key="${requireResidentKey}"
              data-user-verification="${userVerificationRequirement}" data-timeout="${createTimeout?c}"
              data-exclude-credential-ids="${excludeCredentialIds}"
              data-label-on="${msg("passkeyLabelOn")}" data-label-fallback="${msg("passkeyLabelFallback")}"
              data-label-iphone="${msg("passkeyLabelIphone")}" data-label-android="${msg("passkeyLabelAndroid")}"
              data-label-computer="${msg("passkeyLabelComputer")}">
            <input type="hidden" name="clientDataJSON"/>
            <input type="hidden" name="attestationObject"/>
            <input type="hidden" name="publicKeyCredentialId"/>
            <input type="hidden" name="authenticatorLabel"/>
            <input type="hidden" name="transports"/>
            <input type="hidden" name="authenticatorAttachment"/>
            <input type="hidden" name="error"/>
        </form>
        <div class="klon-buttons">
            <button type="button" id="passkey-create" class="klon-button klon-button-main">${msg("passkeyCreateContinue")}</button>
            <form class="klon-buttons" action="${url.loginAction}" method="post">
                <button type="submit" name="cancel-aia" value="true" class="klon-button klon-button-quiet">${msg("passkeyCreateCancel")}</button>
            </form>
        </div>
        <#-- Our own file, never inline script: a strict Content-Security-Policy can allow it by origin alone. -->
        <script src="${url.resourcesPath}/js/passkey-create.js" defer></script>
    </#if>
</@layout.registrationLayout>
