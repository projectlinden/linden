<#--
  The email-code page, in two steps:
    step "address" – type your email, get a code
    step "code"    – type the code from the email
  Every address gets exactly the same page – known or not (rule E).
  Never add ?no_esc to typedAddress: it is what a stranger typed.
-->
<#import "template.ftl" as layout>
<@layout.registrationLayout displayMessage=true; section>
    <#if section = "header">
        <#if step == "code">${msg("emailCodeTitle")}<#else>${msg("emailCodeAddressTitle")}</#if>
    <#elseif section = "form">
        <form id="email-code-form" action="${url.loginAction}" method="post">
            <#if step == "code">
                <p>${msg("emailCodeSentTo", typedAddress)}</p>
                <div class="${properties.kcFormGroupClass!}">
                    <label for="code" class="${properties.kcLabelClass!}">${msg("emailCodeLabel")}</label>
                    <input id="code" name="code" type="text" class="${properties.kcInputClass!}"
                           inputmode="numeric" autocomplete="one-time-code" maxlength="10"
                           autofocus required/>
                </div>
                <button type="submit" name="action" value="check" class="${properties.kcButtonClass!} ${properties.kcButtonPrimaryClass!}">
                    ${msg("emailCodeLogIn")}
                </button>
                <button type="submit" name="action" value="resend" formnovalidate class="${properties.kcButtonClass!} ${properties.kcButtonSecondaryClass!}">
                    ${msg("emailCodeResend")}
                </button>
                <button type="submit" name="action" value="change" formnovalidate class="${properties.kcButtonClass!} ${properties.kcButtonSecondaryClass!}">
                    ${msg("emailCodeOtherAddress")}
                </button>
            <#else>
                <div class="${properties.kcFormGroupClass!}">
                    <label for="address" class="${properties.kcLabelClass!}">${msg("emailCodeAddressLabel")}</label>
                    <input id="address" name="address" type="email" class="${properties.kcInputClass!}"
                           value="${(typedAddress)!''}" autocomplete="username" maxlength="254"
                           autofocus required/>
                </div>
                <button type="submit" name="action" value="send" class="${properties.kcButtonClass!} ${properties.kcButtonPrimaryClass!}">
                    ${msg("emailCodeSend")}
                </button>
            </#if>
        </form>
    </#if>
</@layout.registrationLayout>
