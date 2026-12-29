<#-- One of Keycloak's own emails – Klön never sends it. Overridden so Keycloak's words and links can never reach anyone
     (SEC-021); EmailTemplatesTest keeps this list complete. Keycloak's template mail needs an HTML part too. -->
<#import "template.ftl" as layout>
<@layout.emailLayout>
    <p>${msg("otherEmailLine")}</p>
    <p>${msg("emailCodeSignature")}</p>
</@layout.emailLayout>
