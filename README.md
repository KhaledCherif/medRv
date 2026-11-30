# mediRdv

> Prenez soin de votre temps.

mediRdv is a university-scale doctor appointment platform. It is being built as a contract-first microservices project with Angular, Spring Boot, PostgreSQL, RabbitMQ, gRPC, and SOAP.

## Current increment

The repository currently provides the local infrastructure foundation. Application services and the Angular interface will be added as separate, reviewed increments after their contracts and acceptance criteria are confirmed.

## Prerequisites

- Docker Desktop with Docker Compose v2
- Git

Java 17, Maven, Node.js, and Angular will be required once their respective application increments begin.

## Run local infrastructure

1. Create your local configuration file:

   ```powershell
   Copy-Item .env.example .env
   ```

2. Change the development-only passwords in `.env`. Do not commit this file.

3. Start PostgreSQL and RabbitMQ:

   ```powershell
   docker compose up -d
   ```

4. Confirm both services are healthy:

   ```powershell
   docker compose ps
   ```

RabbitMQ Management is available at `http://localhost:15672`. Sign in with the RabbitMQ credentials from your local `.env` file. PostgreSQL is exposed at `localhost:5432` by default.

## Stop local infrastructure

```powershell
docker compose down
```

The named development volumes are retained so data survives a restart. To intentionally remove local infrastructure data, run `docker compose down --volumes`.

## Troubleshooting

- **A port is already in use:** choose unused values for the port variables in `.env`, then run `docker compose up -d` again.
- **A container is not healthy:** inspect it with `docker compose logs postgres` or `docker compose logs rabbitmq`.
- **Credentials no longer work after changing `.env`:** the database and broker retain initialized credentials in their named volumes. For disposable local data, stop the stack with `docker compose down --volumes`, then start it again.

## Repository direction

```text
backend/       Spring Boot gateway and business services
frontend/      Angular application
contracts/     Reviewed REST, gRPC, event, and SOAP contracts
docs/          Product, architecture, workflow, and ADR documentation
infrastructure/ Future Docker and deployment assets
```

The active working branch is `develop`; focused work should use short-lived branches such as `feature/<name>`. Do not commit directly to `main` or `develop`.

## Security note

The example values are development-only placeholders. Never commit real credentials, tokens, patient information, or insurer data.
