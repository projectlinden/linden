<#--
  The logout question (UX-003, 2026-12-29): Try again on the front door after a logout that didn't finish sends the
  logout without the ID token, so Keycloak asks once. Log out is a plain POST form with Keycloak's own session_code –
  no inline script (Keycloak's page has an onsubmit, which the strict Content-Security-Policy would block). Cancel
  leads to the app's front door (the client's base address); left out when Keycloak says so (skipLink) or no base
  address is known.
-->
<#import "template.ftl" as layout>
<@layout.registrationLayout displayMessage=false showAnotherWayIfPresent=false pageTitleKey="logoutPageTitle"; section>
    <#if section = "form">
        <div class="klon-words">
            <h1 class="klon-line">${msg("logoutLine")}</h1>
        </div>
        <form class="klon-buttons" action="${url.logoutConfirmAction}" method="post">
            <input type="hidden" name="session_code" value="${logoutConfirm.code}"/>
            <button type="submit" name="confirmLogout"
                    class="klon-button klon-button-main">${msg("logoutLogOut")}</button>
        </form>
        <#if !logoutConfirm.skipLink && (client.baseUrl)?has_content>
            <div class="klon-buttons">
                <a href="${client.baseUrl}" class="klon-button klon-button-quiet">${msg("logoutCancel")}</a>
            </div>
        </#if>
    </#if>
</@layout.registrationLayout>
