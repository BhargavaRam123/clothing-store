# Clothing store

Angular storefront and admin area, Spring Boot API, PostgreSQL. Payments through Razorpay (test mode), hosted on free plans for now ([how](docs/hosting.md)).

## Run it locally

Needs Java 21, Node 26 and Docker Desktop.

```sh
docker compose up -d                                             # database, image storage, and pretend Google and payments
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local   # API on :8080
cd frontend && npm ci && npm start                               # site on :4200
```

In PowerShell, use `.\mvnw.cmd` and put quotes around `"-Dspring-boot.run.profiles=local"`.
API docs, local profile only: http://localhost:8080/swagger-ui.html

## Create the first admin

This works once, then refuses to run again. From Git Bash, with the database running:

```sh
export STORE_SETUP_ADMIN_EMAIL=you@example.com
read -rs STORE_SETUP_ADMIN_PASSWORD && export STORE_SETUP_ADMIN_PASSWORD   # typed, not saved in history
docker compose --profile app run --rm --build -e STORE_SETUP_ADMIN_EMAIL -e STORE_SETUP_ADMIN_PASSWORD backend
```

## Add sample products

`bash scripts/add-samples.sh` publishes the products in [samples](samples/) to the online shop. For your local copy, run this from Git Bash:

```sh
MSYS_NO_PATHCONV=1 docker compose --profile app run --rm -v "$(pwd -W 2>/dev/null || pwd)/samples:/samples:ro" -e STORE_SETUP_SAMPLES_FOLDER=/samples backend
```

## Check it

- Backend: `./mvnw verify` (format, unit tests, Postgres tests, 80% coverage). Fix formatting with `./mvnw spotless:apply`.
- Frontend: `npm run format:check`, `npm run lint`, `npm test`, `npm run build`. Fix formatting with `npm run format`.
- Browser: `npm run e2e` from `frontend`, in Git Bash. It uses a separate, temporary database, but stop your local copy first because the ports are the same. Run `npx playwright install chromium` once beforehand.

- Mutation testing: `./mvnw test-compile -Pmutation` from `backend` breaks the order and payment code on purpose and checks that a test notices. It takes a few minutes, so GitHub runs it weekly instead of on every change.

CI runs the same commands on every pull request. Design notes are in [docs](docs/).
