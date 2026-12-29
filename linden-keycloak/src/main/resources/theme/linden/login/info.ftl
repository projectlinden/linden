<#--
  Keycloak's info page (UX-003, 2026-12-29): its catch-all for short messages ("You're already logged in", "Your
  account is updated"). Rare on our paths. One text for every message – never Keycloak's own (message.summary), which
  could name a person or an account state (rule E). Back to Klön goes to the address Keycloak chose for this moment
  (pageRedirectUri – already an allowed return address of the client), else the app's base address. Keycloak's
  "proceed with this action" link (actionUri) is left out: it only belongs to email links Klön never sends (SEC-021).
-->
<#import "template.ftl" as layout>
<@layout.registrationLayout displayMessage=false showAnotherWayIfPresent=false pageTitleKey="infoPageTitle"; section>
    <#if section = "form">
        <div class="klon-words">
            <h1 class="klon-line">${msg("infoLine")}</h1>
        </div>
        <#assign backAddress = (pageRedirectUri)!(client.baseUrl)!"">
        <#if backAddress?has_content>
            <div class="klon-buttons">
                <a href="${backAddress}" class="klon-button klon-button-main">${msg("infoBackToApp")}</a>
            </div>
        </#if>
    </#if>
</@layout.registrationLayout>
