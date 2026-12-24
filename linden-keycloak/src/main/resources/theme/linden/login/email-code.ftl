<#--
  The email-code page (UX-003, finished 2026-12-23), in two steps:
    step "address" – type your email, get a code
    step "code"    – type the code from the email
  Every address gets exactly the same page – known or not (rule E). It works with scripts off: the only script,
  js/code-field.js, just keeps the code field to digits so a pasted "827 163" fits the boxes.
  Never add ?no_esc to typedAddress: it is what a stranger typed.
-->
<#import "template.ftl" as layout>
<#--
  The error sits between the field and its button (UX-003, 2026-12-24) – where the eye already is – so this page shows
  it itself (displayMessage=false below). Plainly escaped: our texts never need HTML.
-->
<#macro note>
    <#if message?has_content>
        <p class="klon-note" role="alert">${message.summary}</p>
    </#if>
</#macro>
<#-- The other way in (the passkey), if this login offers one – absent on the invitation path, so no Back there. -->
<#assign otherWay = "">
<#if auth?? && auth.authenticationSelections??>
    <#list auth.authenticationSelections as way>
        <#if way.displayName != "passkey-or-code-display-name">
            <#assign otherWay = way.authExecId>
        </#if>
    </#list>
</#if>
<#-- A page where you type: built top down (klon-typing), so the keyboard never covers the field or its button. -->
<@layout.registrationLayout bodyClass="klon-typing" displayMessage=false showAnotherWayIfPresent=false pageTitleKey="emailCodePageTitle"; section>
    <#if section = "header">
        <#if step == "code">${msg("emailCodeTitle")}<#else>${msg("emailCodeAddressTitle")}</#if>
    <#elseif section = "subtitle">
        <#if step == "code">
            <p class="klon-text">${msg("emailCodeSentTo")} <strong>${typedAddress}</strong></p>
            <form class="klon-inline" action="${url.loginAction}" method="post">
                <span class="klon-text">${msg("emailCodeNotRight")}</span>
                <button type="submit" name="action" value="change" formnovalidate class="klon-link">${msg("emailCodeChangeIt")}</button>
            </form>
        <#else>
            <p class="klon-text">${msg("emailCodeAddressIntro")}</p>
        </#if>
    <#elseif section = "form">
        <#if step == "code">
            <form id="email-code-form" class="klon-form klon-code-form" action="${url.loginAction}" method="post">
                <div class="klon-code">
                    <label for="code" class="klon-visually-hidden">${msg("emailCodeLabel")}</label>
                    <div class="klon-code-boxes" aria-hidden="true"><span></span><span></span><span></span><span></span><span></span><span></span></div>
                    <input id="code" name="code" type="text" class="klon-code-input"
                           inputmode="numeric" autocomplete="one-time-code" maxlength="10" autofocus required/>
                </div>
                <@note/>
                <#-- Always a Log in button, right under the boxes: no script ever submits for the person (UX-003 item 4). -->
                <button type="submit" name="action" value="check" class="klon-button klon-button-main">${msg("emailCodeLogIn")}</button>
            </form>
            <#-- Our own file, never inline script: a strict Content-Security-Policy can allow it by origin alone. -->
            <script src="${url.resourcesPath}/js/code-field.js" defer></script>
            <p class="klon-info">${msg("emailCodeInfo")}</p>
            <#-- "Send a new code" shows after a minute (CSS only) – at once when the code doesn't work any more. -->
            <form class="klon-resend<#if codeNoLongerWorks?? && codeNoLongerWorks> klon-resend-now</#if>" action="${url.loginAction}" method="post">
                <p class="klon-text">${msg("emailCodeSpam")}</p>
                <button type="submit" name="action" value="resend" formnovalidate class="klon-button klon-button-quiet">${msg("emailCodeResend")}</button>
            </form>
        <#else>
            <form id="email-code-form" class="klon-form" action="${url.loginAction}" method="post">
                <div class="klon-field">
                    <label for="address" class="klon-field-label">${msg("emailCodeAddressLabel")}</label>
                    <input id="address" name="address" type="email" class="klon-field-input"
                           value="${(typedAddress)!''}" autocomplete="username" maxlength="254" autofocus required/>
                </div>
                <@note/>
                <button type="submit" name="action" value="send" class="klon-button klon-button-main">${msg("emailCodeSend")}</button>
            </form>
            <#if otherWay?has_content>
                <form class="klon-buttons" action="${url.loginAction}" method="post">
                    <input type="hidden" name="authenticationExecution" value="${otherWay}"/>
                    <button type="submit" class="klon-button klon-button-quiet">‹ ${msg("emailCodeBack")}</button>
                </form>
            </#if>
        </#if>
    </#if>
</@layout.registrationLayout>
