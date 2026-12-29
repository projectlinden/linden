<#--
  The page-expired page (UX-003 item 5): the back button or a reload in the middle of a login. Keycloak's own page
  offers two "click here" links; we show one sentence and Start again, which leads to the app's front door (the
  client's base address, LINDEN_APP_URL) – from there Log in starts a clean login. A login was running, so the client
  is known; if its base address were ever missing, Keycloak's own restart address keeps a way on.
-->
<#import "template.ftl" as layout>
<@layout.registrationLayout displayMessage=false showAnotherWayIfPresent=false pageTitleKey="pageExpiredPageTitle"; section>
    <#if section = "form">
        <div class="klon-words">
            <h1 class="klon-line">${msg("pageExpiredLine")}</h1>
        </div>
        <div class="klon-buttons">
            <a href="${(client.baseUrl)!url.loginRestartFlowUrl}"
               class="klon-button klon-button-main">${msg("pageExpiredStartAgain")}</a>
        </div>
    </#if>
</@layout.registrationLayout>
