<#--
  Creating a passkey didn't work (UX-003 item 7) – Keycloak shows this page for every real failure, with its own
  message. We show the create page again (the same words, low) with one calm note instead, never Keycloak's reasons. Try again is a plain form
  (no script): it asks Keycloak for a fresh create page. Cancel always – the page is only reached from the app.
  A cancelled phone prompt never comes here: js/passkey-create.js just stays on the create page.
-->
<#import "template.ftl" as layout>
<@layout.registrationLayout displayMessage=false showAnotherWayIfPresent=false pageTitleKey="passkeyCreatePageTitle"; section>
    <#if section = "form">
        <div class="klon-words">
            <h1 class="klon-line">${msg("passkeyCreateTitle")}</h1>
            <p class="klon-text">${msg("passkeyCreateLine")}</p>
        </div>
        <p class="klon-note" role="alert">${msg("passkeyCreateFailed")}</p>
        <form class="klon-buttons" action="${url.loginAction}" method="post">
            <input type="hidden" name="authenticationExecution" value="${(execution)!''}"/>
            <button type="submit" name="isSetRetry" value="retry" class="klon-button klon-button-main">${msg("passkeyCreateTryAgain")}</button>
        </form>
        <form class="klon-buttons" action="${url.loginAction}" method="post">
            <button type="submit" name="cancel-aia" value="true" class="klon-button klon-button-quiet">${msg("passkeyCreateCancel")}</button>
        </form>
    </#if>
</@layout.registrationLayout>
