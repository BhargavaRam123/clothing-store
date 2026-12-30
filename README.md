# Clothing store

Angular storefront and admin area, Spring Boot API, PostgreSQL. Payments through Razorpay (test mode), hosted on AWS Mumbai.

## Run it locally

Needs Java 21, Node 26 and Docker Desktop.

```sh
docker compose up -d db                                          # database
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local   # API on :8080
cd frontend && npm ci && npm start                               # site on :4200
```

In PowerShell, use `.\mvnw.cmd` and put quotes around `"-Dspring-boot.run.profiles=local"`.
API docs, local profile only: http://localhost:8080/swagger-ui.html

## Check it

- Backend: `./mvnw verify` (format, unit tests, Postgres tests, 80% coverage). Fix formatting with `./mvnw spotless:apply`.
- Frontend: `npm run format:check`, `npm run lint`, `npm test`, `npm run build`. Fix formatting with `npm run format`.

CI runs the same commands on every pull request. Design notes are in [docs](docs/).
