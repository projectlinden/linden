# Linden

![CI](https://github.com/projectlinden/linden/actions/workflows/ci.yml/badge.svg)

> A calm, private place for the people you actually know. Made in the Nordics.

Linden is the code name of a private, end-to-end encrypted social app for family and friends –
a Nordic alternative to Instagram, Facebook, Snapchat and WhatsApp. No ads, no strangers, no AI.
The product is called **Klön** (from Low German *klönen* – a cosy, unhurried chat with people you know). The name lives
only in what people see – texts, the app icon, emails – never in the code, which keeps saying `linden`.
Inside the app, a group of people is called a *kreds* (Danish for *circle*).

**Status:** early prototype – the web app is being built (login and the front door are done; the API client is next).
Only the owner tests it so far; family and friends come once the real encryption is in.

## Stack

Java 25 · Spring Boot 4 · Postgres · Keycloak · S3 (Garage locally) · Prometheus, Grafana, Loki · React + Vite +
TypeScript (web app, started)

## Getting started

Requires Java 25, Docker and Docker Compose – and for the web app, Node 26 (
see [Web app – first run](docs/local-setup.md#web-app--first-run)).

```bash
cp .env.example .env # then replace every change-me in .env

```

```bash
./mvnw -pl linden-keycloak package # our Keycloak plugin – Keycloak loads it on start (ADR-0012)
```

```bash
# Everything: Postgres, Keycloak, Garage + monitoring (Prometheus, Grafana, Loki, Fluent Bit)
docker compose -f docker-compose.yml -f docker-compose.monitoring.yml up -d
```

```bash
./mvnw verify # build all modules and run all tests
```

Without monitoring (faster, less memory): `docker compose up -d` starts only Postgres, Keycloak and Garage.
Compose then warns about "orphan containers" if monitoring ran before – that is harmless; never add
`--remove-orphans`, it would delete the monitoring containers. Stop with the same `-f` options you started with.

| Service          | Address                     |
|------------------|-----------------------------|
| Postgres         | `localhost:5432`            |
| Garage (S3)      | http://localhost:3900       |
| Keycloak (admin) | http://localhost:8180/admin |
| Grafana          | http://localhost:3000       |
| Prometheus       | http://localhost:9090       |

First start? See [docs/local-setup.md](docs/local-setup.md) (Garage setup, Keycloak test user) and
[docs/operations/monitoring.md](docs/operations/monitoring.md) (Linux: the app's metrics port and the firewall rule).

## Documentation

- [Local setup](docs/local-setup.md) – first start, Keycloak, Garage, tokens with Bruno
- [Web app](web/README.md) – the npm workspace: what each file is for, the commands, the rules
- [How we write code](docs/code-style.md) – the checklist every change follows, web app and backend
- [Project rules](docs/project-rules.md) – what the "Project rules" CI job checks, and what to do when it is red
- [Architecture](docs/architecture/) – login (`auth-flow.md`) and end-to-end encryption (`encryption-flow.md`)
- [Operations](docs/operations/) – monitoring and the log inventory

## Licence

Not yet licensed – all rights reserved. Planned: open source (AGPL-3.0) before going public.
