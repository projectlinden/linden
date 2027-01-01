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
  The logo with the name (UX-017, changed 2027-01-01): the ö on a horizon beside "Klön" (Nunito 800), the icon as tall as
  the K – the same drawing as the app's AppLockup, inline so its colours come from the tokens (light and dark, and later
  the app's own choice). Screen readers hear "Klön" once. No xmlns: inside an HTML page the browser knows
  an <svg> without it.
-->
<#macro lockup>
    <svg class="klon-lockup" role="img" aria-label="Klön" viewBox="0 -726 3005 737">
        <svg x="0" y="-714" width="723" height="723" viewBox="0 0 100 100" aria-hidden="true">
            <defs>
                <clipPath id="klon-tile"><rect width="100" height="100" rx="23"/></clipPath>
            </defs>
            <rect width="100" height="100" rx="23" fill="var(--brand)"/>
            <g clip-path="url(#klon-tile)">
                <rect y="64" width="100" height="100" fill="var(--brand-horizon)"/>
                <circle cx="50" cy="56" r="18" fill="none" stroke="var(--brand-mark)" stroke-width="10"/>
                <circle cx="39" cy="25" r="6.5" fill="var(--brand-dot-1)"/>
                <circle cx="61" cy="25" r="6.5" fill="var(--brand-dot-2)"/>
            </g>
            <rect x="1" y="1" width="98" height="98" rx="22" fill="none" stroke="var(--brand-edge)" stroke-width="2"/>
        </svg>
        <g fill="var(--brand-wordmark)" transform="translate(854.44 0) scale(1 -1)">
            <path transform="translate(0 0)"
                  d="M149 -9Q111 -9 91.0 12.0Q71 33 71 71V635Q71 673 91.0 693.5Q111 714 149 714Q186 714 206.0 693.5Q226 673 226 635V398H228L494 676Q511 694 529.5 703.5Q548 713 572 713Q607 713 622.5 695.0Q638 677 636.0 653.0Q634 629 614 608L380 368L628 103Q651 78 651.5 52.0Q652 26 634.5 8.5Q617 -9 583 -9Q554 -9 536.5 3.0Q519 15 498 38L228 322H226V71Q226 33 206.5 12.0Q187 -9 149 -9Z"/>
            <path transform="translate(688 0)"
                  d="M235 -11Q146 -11 102.0 38.5Q58 88 58 186V637Q58 675 77.5 694.5Q97 714 134 714Q170 714 189.5 694.5Q209 675 209 637V192Q209 151 226.5 131.5Q244 112 273 112Q281 112 288.0 113.0Q295 114 303 114Q319 116 325.5 104.5Q332 93 332 59Q332 29 320.0 13.5Q308 -2 283 -7Q273 -8 260.0 -9.5Q247 -11 235 -11Z"/>
            <path transform="translate(1021 0)"
                  d="M294 -11Q215 -11 156.5 20.0Q98 51 66.0 109.0Q34 167 34 246Q34 305 52.0 352.0Q70 399 104.5 432.5Q139 466 187.0 483.5Q235 501 294 501Q373 501 431.5 470.0Q490 439 522.5 382.0Q555 325 555 246Q555 186 536.5 139.0Q518 92 484.0 58.0Q450 24 401.5 6.5Q353 -11 294 -11ZM294 102Q327 102 351.0 118.0Q375 134 389.0 165.5Q403 197 403 246Q403 319 373.0 353.5Q343 388 294 388Q262 388 237.5 373.0Q213 358 199.5 326.5Q186 295 186 246Q186 173 216.0 137.5Q246 102 294 102ZM393 585Q359 585 340.5 603.5Q322 622 322 656Q322 690 340.5 708.0Q359 726 393 726Q427 726 445.0 708.0Q463 690 463 656Q463 622 445.0 603.5Q427 585 393 585ZM196 585Q162 585 143.5 603.5Q125 622 125 656Q125 690 143.5 708.0Q162 726 196 726Q230 726 248.0 708.0Q266 690 266 656Q266 622 248.0 603.5Q230 585 196 585Z"/>
            <path transform="translate(1610 0)"
                  d="M134 -9Q97 -9 77.5 11.0Q58 31 58 68V423Q58 460 77.5 479.5Q97 499 132 499Q168 499 187.0 479.5Q206 460 206 423V419Q228 454 264 475Q309 501 367 501Q426 501 464.0 478.5Q502 456 521.0 410.5Q540 365 540 295V68Q540 31 520.5 11.0Q501 -9 464 -9Q428 -9 408.5 11.0Q389 31 389 68V288Q389 339 370.5 361.5Q352 384 314 384Q266 384 237.5 354.0Q209 324 209 274V68Q209 -9 134 -9Z"/>
        </g>
    </svg>
</#macro>
