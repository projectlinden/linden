<#--
  Our own layout for every HTML email part – a bare page, nothing else (SEC-021). Owned here, so a logo, picture or
  footer link that a later Keycloak version adds to its layout can never reach a Klön email; EmailTemplatesTest checks
  that this file exists and carries no link.
-->
<#macro emailLayout>
<html lang="en">
<body>
<#nested>
</body>
</html>
</#macro>
