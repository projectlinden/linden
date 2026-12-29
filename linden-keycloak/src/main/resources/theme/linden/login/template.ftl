<#--
  The frame of every Keycloak page (UX-003): the front door's family – its warm light in both themes, one centred
  column. The same structure as the app's FrontLayout + CalmPage, in plain HTML: no framework, works without scripts.
  Two ways to stand (DESIGN.md § 4, 2026-12-24):
    pages with only buttons – bottom up: the action low, where the thumb is, the lockup and words centred above;
    pages where you type    – top down: pass bodyClass="klon-typing", and the field and its button sit right under
                              the heading, so the phone's keyboard never covers them.

  Keycloak's own pages call registrationLayout with sections: "header" (the heading), "form" (fields and buttons),
  "info" and "socialProviders" (unused – kept so Keycloak's pages still render). Our own pages may add "subtitle" (a
  few words under the heading) and pageTitleKey (the tab's title, "… – Klön").
-->
<#macro registrationLayout bodyClass="" displayInfo=false displayMessage=true displayRequiredFields=false showAnotherWayIfPresent=true pageTitleKey="pageTitle">
    <!DOCTYPE html>
    <html lang="en">
    <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
        <meta name="color-scheme" content="light dark">
        <meta name="robots" content="noindex, nofollow">
        <title>${msg(pageTitleKey)}</title>
        <link rel="icon" type="image/svg+xml" href="${url.resourcesPath}/img/favicon.svg">
        <#list properties.styles?split(" ") as style>
            <link rel="stylesheet" href="${url.resourcesPath}/${style}">
        </#list>
        <#if scripts??>
            <#list scripts as script>
                <script src="${script}" type="text/javascript"></script>
            </#list>
        </#if>
        <script src="${url.resourcesPath}/js/history.js" defer></script>
        <#--
          No end tag for the head here, on purpose – HTML allows leaving it out, and the browser closes the head at <body>.
          After every form post Keycloak puts an inline script in front of that end tag (BrowserHistoryHelper) – our strict
          Content-Security-Policy blocks it, so js/history.js does the same job from a file. Without the tag, Keycloak finds
          nowhere to put its script and adds nothing. ThemeFrameTest guards it: don't add the tag back.
        -->
    <body class="${bodyClass}">
    <main class="klon-page">
        <div class="klon-frame">
            <div class="klon-welcome">
                <div class="klon-message">
                    <@lockup/>
                    <@people/>
                    <h1 class="klon-title"><#nested "header"></h1>
                    <div class="klon-subtitle"><#nested "subtitle"></div>
                </div>
            </div>
            <div class="klon-action">
                <#if displayMessage && message?has_content>
                    <p class="klon-note" role="alert">${kcSanitize(message.summary)?no_esc}</p>
                </#if>
                <#nested "form">
                <#if auth?has_content && auth.showTryAnotherWayLink() && showAnotherWayIfPresent>
                    <form action="${url.loginAction}" method="post" class="klon-buttons">
                        <input type="hidden" name="tryAnotherWay" value="on">
                        <button type="submit" class="klon-button klon-button-quiet">${msg("doTryAnotherWay")}</button>
                    </form>
                </#if>
                <#nested "socialProviders">
                <#if displayInfo>
                    <#nested "info">
                </#if>
            </div>
            <div class="klon-footer"></div>
        </div>
    </main>
    </body>
    </html>
</#macro>

<#--
  The people under the lockup (UX-003, 2026-12-27 – "the coloured circles give the pages their warmth"): the same five
  made-up faces as the app's front door, decoration only – hidden from screen readers. Smaller on pages where you type
  (klon-typing), so the field and its button stay high.
-->
<#macro people>
    <div class="klon-people" aria-hidden="true">
        <#list [["AJ", "cloudberry"], ["EH", "fjord"], ["L", "moss"], ["M", "lingonberry"], ["IK", "sea"]] as person>
            <span class="klon-person klon-person-${person[1]}">${person[0]}</span>
        </#list>
    </div>
</#macro>

<#--
  The logo with the name: the icon beside "Klön", drawn inline so its colours come from the tokens (light and dark,
  and later the app's own choice). Screen readers hear "Klön" once. No xmlns: inside an HTML page the browser knows
  an <svg> without it.
-->
<#macro lockup>
    <svg class="klon-lockup" role="img" aria-label="Klön" viewBox="0 0 3412 885">
        <g transform="scale(9.223958333333334)">
            <rect width="96" height="96" rx="24" fill="var(--brand)"/>
            <circle cx="36" cy="24" r="8.5" fill="var(--brand-dot-1)"/>
            <circle cx="60" cy="24" r="8.5" fill="var(--brand-dot-2)"/>
            <circle cx="48" cy="59" r="20" fill="none" stroke="var(--brand-mark)" stroke-width="10"/>
        </g>
        <g fill="var(--brand-wordmark)" transform="translate(1123.0 817.75) scale(1 -1)">
            <path d="M32 0V49H63Q80 49 94.0 53.0Q108 57 117.0 70.5Q126 84 126 111V602Q126 630 117.0 643.5Q108 657 94.0 661.0Q80 665 63 665H32V714H356V665H325Q308 665 293.5 660.5Q279 656 270.5 642.0Q262 628 262 598V346L437 541Q459 564 470.5 582.0Q482 600 487.5 614.0Q493 628 493 640Q493 655 480.5 660.5Q468 666 440 666V714H692V666Q666 666 643.5 655.0Q621 644 598.5 623.5Q576 603 552 576L414 424L610 129Q630 100 647.5 82.5Q665 65 683.5 57.0Q702 49 722 49H726V0H688Q634 0 598.5 5.0Q563 10 540.5 21.0Q518 32 502.0 49.0Q486 66 471 91L321 328L262 274V116Q262 87 270.5 72.5Q279 58 293.5 53.5Q308 49 325 49H356V0Z"/>
            <path transform="translate(721 0)"
                  d="M16 0V49H28Q49 49 66.0 54.5Q83 60 93.0 75.5Q103 91 103 120V647Q103 676 91.0 689.5Q79 703 62.0 707.0Q45 711 28 711H16V760H233V120Q233 91 243.0 75.5Q253 60 270.5 54.5Q288 49 308 49H321V0Z"/>
            <path transform="translate(1057 0)"
                  d="M298 -10Q183 -10 116.5 59.5Q50 129 50 270Q50 410 113.5 479.0Q177 548 301 548Q417 548 483.0 479.0Q549 410 549 270Q549 129 485.5 59.5Q422 -10 298 -10ZM300 49Q343 49 368.5 74.0Q394 99 405.0 148.5Q416 198 416 270Q416 379 389.5 433.5Q363 488 299 488Q235 488 209.0 433.5Q183 379 183 270Q183 161 209.5 105.0Q236 49 300 49ZM397 626Q373 626 355.0 640.0Q337 654 337 688Q337 723 355.0 736.5Q373 750 397 750Q420 750 438.0 736.5Q456 723 456 688Q456 654 438.0 640.0Q420 626 397 626ZM197 626Q173 626 155.5 640.0Q138 654 138 688Q138 723 155.5 736.5Q173 750 197 750Q220 750 238.5 736.5Q257 723 257 688Q257 654 238.5 640.0Q220 626 197 626Z"/>
            <path transform="translate(1657 0)"
                  d="M23 0V49H30Q53 49 70.0 53.5Q87 58 97.0 73.5Q107 89 107 119V421Q107 450 97.5 464.0Q88 478 71.5 482.5Q55 487 33 487H28V536H220L233 461H238Q265 508 301.5 528.0Q338 548 392 548Q472 548 515.0 502.0Q558 456 558 354V120Q558 89 566.0 74.0Q574 59 589.5 54.0Q605 49 627 49H632V0H428V335Q428 400 408.5 435.5Q389 471 338 471Q301 471 278.5 449.0Q256 427 246.5 391.0Q237 355 237 313V115Q237 86 246.5 72.0Q256 58 272.5 53.5Q289 49 311 49H316V0Z"/>
        </g>
    </svg>
</#macro>
