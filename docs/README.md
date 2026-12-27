# Documentation

Every doc in this repository, in one place. A new doc gets its line here in the same pull request.

**Words:** the code and these docs say *circle* and *post*; the app shows them as *kreds* and *glimt*.

## Getting started

- [README](../README.md) – what Linden is, the stack, how to start everything
- [Local setup](local-setup.md) – first start, Keycloak, Garage, Mailpit, logging in, local HTTPS for a phone
- [Web app](../web/README.md) – the npm workspace: what each file is for, the commands, the web rules

## How it works

- [Login and identity](architecture/auth-flow.md) – Keycloak for login, Postgres for circles, and how they connect
- [Encryption](architecture/encryption-flow.md) – end-to-end encryption with MLS behind our own crypto adapter (design)

## Security

- [Security](security.md) – every security rule: why, where in the code, which test proves it, and the open points

## Operations

- [Monitoring](operations/monitoring.md) – metrics, health, logs and alerts, without ever seeing what people share
- [Log inventory](operations/log-inventory.md) – what each service logs and where personal data could slip in

## Rules and FAQ

- [How we write code](code-style.md) – the rules every change follows, web app and backend
- [Project rules](project-rules.md) – what the "Project rules" CI job checks, and what to do when it is red
- [FAQ](faq.md) – why the code is the way it is
