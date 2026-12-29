<#--
  Keycloak's error page (UX-003 item 5, "anything else"): an old tab after the login ran out, a broken login address.
  One calm sentence for every error – never Keycloak's own reason (message.summary), which could tell people apart
  and reads like an enterprise tool. The way back leads to the app's front door: the client's base address
  (LINDEN_APP_URL). Without a known client (a broken address names none) there is nowhere safe to send people,
  so the button is left out rather than guessed.
-->
<#import "template.ftl" as layout>
<@layout.registrationLayout displayMessage=false showAnotherWayIfPresent=false pageTitleKey="errorPageTitle"; section>
    <#if section = "form">
        <div class="klon-words">
            <h1 class="klon-line">${msg("errorLine")}</h1>
        </div>
        <#if (client.baseUrl)?has_content>
            <div class="klon-buttons">
                <a href="${client.baseUrl}" class="klon-button klon-button-main">${msg("errorBackToStart")}</a>
            </div>
        </#if>
    </#if>
</@layout.registrationLayout>
