# LuxeRetail Flash Sale – Java microservices on Azure (OUSL Cloud Computing, Case Study 4)

Two Spring Boot 4.1 (Java 21) REST microservices for a 24-hour global flash sale. They are deployed to **Azure Container Apps**, which scales out on HTTP load and back to zero off-peak. A **GitHub Actions DevSecOps pipeline** builds, scans and ships them.

```
Shoppers ─► Storefront (Azure Storage static website, optional Front Door CDN)
              │ REST
              ▼
   ┌──────────────── Azure Container Apps environment (Consumption) ─────────────────┐
   │  order-service  ──REST──►  inventory-service                                       │
   │  (0..30 replicas)           (0..30 replicas, atomic stock reservation)            │
   └────────┬───────────────────────────┬──────────────────────────────────────────────┘
            ▼                           ▼
   PostgreSQL Flexible Server: orderdb | inventorydb      Key Vault (db-password, App Insights conn.)
   Application Insights + Log Analytics (JVM, requests, dependencies)   ACR (images)
```

| Path | What it is |
| --- | --- |
| `common-web/` | Shared validation and sold-out problem responses used by both services |
| `inventory-service/` | Catalogue + `POST /api/inventory/reserve` (one atomic SQL update, so stock is never oversold) |
| `order-service/` | `POST /api/orders` – reserves stock, saves the order, releases stock if the save fails (saga) |
| `.github/workflows/devsecops.yml` | Maven → JaCoCo → PMD complexity gate → SonarQube Cloud quality gate → Trivy fs → Docker → Trivy image → ACR → blue/green deploy |
| `infra/setup.sh` | Creates all Azure resources, managed identities, GitHub OIDC trust, budget alerts and tags |
| `infra/deploy-bluegreen.sh` | Zero-downtime revision switch with smoke test and auto-rollback |
| `infra/flash-sale-mode.sh` | `on` = pre-warm (min 2 replicas, DB started) · `off` = scale to zero, stop DB |
| `infra/teardown.sh` | Deletes everything |
| `load-test/flash-sale.js` | k6 spike test (p95 < 2 s threshold) |
| `frontend/` | Static storefront |

The root Maven parent uses Spring Boot 4.1.4, which manages Spring Framework 7.0.12
and compatible Tomcat, Jackson and JDBC versions for all modules. Docker base images
remain unchanged. Java libraries are packaged inside each service JAR; after a
Maven dependency update, build a fresh JAR and service image before rescanning.
Existing images retain the dependencies they were built with.

## Run locally

```bash
# Option A – no Docker, in-memory H2 databases
mvn install                                   # build + tests + coverage + complexity gate; install shared library for spring-boot:run
mvn -pl inventory-service spring-boot:run     # :8081
mvn -pl order-service spring-boot:run         # :8082  (second terminal)

# Option B – full stack with PostgreSQL
mvn -DskipTests package
docker compose up --build                     # storefront http://localhost:8080
```

Try it:

```bash
curl localhost:8081/api/products
curl -X POST localhost:8082/api/orders -H 'Content-Type: application/json' \
     -d '{"sku":"LUX-WATCH-001","quantity":1,"customerEmail":"me@example.com"}'
```

## Deploy to Azure

```bash
az login
export GITHUB_REPO="<your-user>/luxeretail-flash-sale"
export BUDGET_EMAIL="<you>@example.com"
bash infra/setup.sh
```

Then, in GitHub, add the secret `SONAR_TOKEN` and the variables `SONAR_ORGANIZATION` and `SONAR_PROJECT_KEY`. Then push to `main`. The step-by-step version is in the implementation guide.

## Clean up

```bash
bash infra/teardown.sh
```


## Spring Boot conventions

Each service keeps its `@SpringBootApplication` class in its root package so Spring
can discover all child packages without custom component or entity scans:

```text
com.luxeretail.inventory / com.luxeretail.order
  config/       validated configuration properties and CORS configuration
  controller/   REST endpoints and response mapping
  dto/          request and response records
  exception/    domain exceptions and centralized ProblemDetail handling
  model/        JPA entities and domain enums
  repository/   Spring Data JPA repositories
  service/      business logic and inventory transaction boundaries
  client/       HTTP integration (order-service only)
```

Controllers return response records instead of serializing JPA entities. Existing
API paths, status codes and success response fields are preserved. Order creation
timestamps use database microsecond precision so create and fetch responses agree. Domain errors,
request validation errors, malformed JSON and invalid path parameters return
`application/problem+json`. Validation errors include an `errors` array containing
`field` and `message`; rejected input values are not included.

Application settings use validated `@ConfigurationProperties`. An empty CORS list,
a non-HTTP inventory URL or a non-positive inventory timeout fails startup. The
inventory client translates empty, incomplete, malformed and unexpected error
responses into HTTP 503 through the order API.

### Profiles and database configuration

| Profile | Purpose | Database configuration |
| --- | --- | --- |
| `local` (default) | Development without Docker | In-memory H2; optional `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` overrides |
| `test` | Automated integration tests | Dedicated H2 databases, independent of deployment `DB_*` values |
| `prod` | Docker Compose and Azure | Requires `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `CORS_ALLOWED_ORIGINS` |

Docker Compose and `infra/setup.sh` explicitly activate `prod`. For other deployment
methods, set `SPRING_PROFILES_ACTIVE=prod` and supply the required environment
variables. The order service also requires `INVENTORY_BASE_URL` under `prod`.
Existing Azure apps need the profile environment setting when upgrading.
`CORS_ALLOWED_ORIGINS` is a comma-separated list of storefront origins. Local
defaults allow `http://localhost:8080` and `http://localhost:5173`; set the variable
when serving the storefront elsewhere. Deployments should specify exact origins.

Flyway owns schema changes; Hibernate uses `ddl-auto=validate` to check that entity
mappings agree with the migrated schema. Open Session in View remains disabled.
The order service deliberately does not wrap the remote inventory call and order
save in one local transaction: repository save completes its own transaction before
the service returns, so save or commit failures can trigger stock compensation.

Run `mvn clean verify` from the repository root with Java 21 and Maven installed.
This runs both services' tests, creates executable Boot JARs, produces JaCoCo reports
and enforces the PMD complexity gate. Integration tests cover Flyway startup and
concurrent stock reservations; regression tests cover API errors, configuration
binding and invalid inventory responses.

### Scope of this example

These conventions improve maintainability; the application remains a demonstration.
Production checkout still needs authentication and authorization (including restricted
inventory mutation endpoints), idempotent reservations and order requests, and durable
compensation/reconciliation for process crashes or failed stock releases. The current
compensation is best effort and logs release failures. H2 tests do not replace testing
migrations and concurrency against the deployed PostgreSQL version.

References: [Spring Boot code structure](https://docs.spring.io/spring-boot/4.1/reference/using/structuring-your-code.html),
[externalized configuration](https://docs.spring.io/spring-boot/reference/features/external-config.html),
and [Spring MVC error responses](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-ann-rest-exceptions.html).
