# How we write code

The rules every change follows – web app and backend. Read them before a step; point at them in a review
("rule 4"). Where a tool already checks a rule, it says so in brackets.

Splitting code into small pieces is a **tool, not a goal**: we split when it makes the code easier to read, reuse or
troubleshoot – not otherwise.

1. **Names leave no doubt.** A name says what a thing *is* or *does* (`startLogin`, `isLoggedIn`, `circleMembers`).
   Yes/no names start with `is` / `has` / `can` / `should`. No `data`, `temp`, `util`. `handle` only for event
   handlers (`handleSubmit`), nowhere else.
2. **One job per function, component, class.** If the honest description needs an "and", it is probably two.
3. **Split when it helps:** a piece with its own name and job, or a second place that needs it. Never into five-line
   pieces used once.
4. **One rule, one place.** The same rule, changed for the same reason, lives in one function or one hook of our own.
   Code that only *looks* alike may stay apart – the wrong shared function costs more than a little duplication.
5. **Three kinds of React brick:** `ui/` (props in, look out – knows nothing about the app) · feature components
   (know their subject, get their data through a hook) · pages (only put bricks together). Imports go one way:
   pages → features → ui. `ui` never imports a feature, and one feature never reaches into another's insides.
   *(Not checked yet – an ESLint import rule comes with the first `features/` folder.)*
6. **Logic in plain TypeScript, React only connects it.** Rules that matter (login, retries, names, colours) live in
   plain functions that can be tested without React; components and hooks call them.
7. **Our own hooks in front of libraries** (`useMe()`, not `useQuery` in a page) – but no wrappers that add nothing
   (no `useState` wrapper).
8. **A brick knows its look, the page knows the layout.** Spacing around a brick belongs to whoever places it.
9. **No raw values:** colours and sizes come from the design tokens (`tokens.css`), texts as designed – never made up
   in code. *[checked: Stylelint, for colours]*
10. **TypeScript as a guard:** `strict`, no `any`, no `!` to silence the compiler. States that can't be wrong: one
    union of named cases instead of booleans that can contradict each other. *[checked: TypeScript,
    typescript-eslint `strictTypeChecked`]*
11. **Errors are handled where they happen**, and every failure path says what the person sees. Never swallow an
    error, never catch it just to log it.
12. **Security in code:** no `dangerouslySetInnerHTML`, `eval` or `new Function`; never log tokens, emails or anything
    from the network unchecked; only allow-listed values reach a screen or a log (`security.md`). *[checked in part:
    ESLint]*
13. **Accessible by default:** real buttons, links and labels; a visible focus ring; every tappable thing at least
    44 px; text at least 4.5:1, controls and icons at least 3:1; decoration hidden from screen readers. A component
    isn't done when it only looks right.
14. **Comments say *why*, not *what*.** No dates or decision history in code – that lives in the decision records and
    backlogs.
15. **The same in the backend:** packages by feature, the core knows no HTTP, English only. *[checked: ArchUnit –
    `ArchitectureTest`]* **Records for values** (an answer, a result, an id); **classes for things that do work** –
    even when IntelliJ suggests a record. A record publishes every field, compares by value and prints its fields:
    right for a value, wrong for a service that holds keys, clocks or other services.
16. **The same folder layout everywhere:** web `src/` in `pages/`, `features/`, `ui/`, `router/`, `api/`, `auth/`,
    `lock/`, `sealed/`, `app/`, `styles/` – tests mirrored in `test/` (`web/README.md`); backend packages by feature.
17. **Tests where they protect something.** Backend: rules, security, error paths, integrations, every bug fix. Web:
    only where security is concerned. A test must be able to fail – a check that can never be red is not a test
    (`project-rules.md`).
