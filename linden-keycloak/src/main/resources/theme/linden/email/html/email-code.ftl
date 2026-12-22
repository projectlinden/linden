<#--
  The code email, HTML version. No links, no buttons, no images from elsewhere (SEC-021).
  ${code} is already spaced: "482 913".
-->
<#import "template.ftl" as layout>
<@layout.emailLayout>
    <p>${msg("emailCodeIntro")}</p>
    <p><strong>${code}</strong></p>
    <p>${msg("emailCodeExpiry")}</p>
    <p>${msg("emailCodeNeverShare")}</p>
    <p>${msg("emailCodeNotYou")}</p>
</@layout.emailLayout>
