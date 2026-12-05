# LuxeRetail Flash Sale – Java microservices on Azure (OUSL Cloud Computing, Case Study 4)

Two Spring Boot 3 (Java 21) REST microservices for a 24-hour global flash sale. They are deployed to **Azure Container Apps**, which scales out on HTTP load and back to zero off-peak. A **GitHub Actions DevSecOps pipeline** builds, scans and ships them.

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
| `inventory-service/` | Catalogue + `POST /api/inventory/reserve` (one atomic SQL update, so stock is never oversold) |
| `order-service/` | `POST /api/orders` – reserves stock, saves the order, releases stock if the save fails (saga) |
| `.github/workflows/devsecops.yml` | Maven → JaCoCo → PMD complexity gate → SonarQube Cloud quality gate → Trivy fs → Docker → Trivy image → ACR → blue/green deploy |
| `infra/setup.sh` | Creates all Azure resources, managed identities, GitHub OIDC trust, budget alerts and tags |
| `infra/deploy-bluegreen.sh` | Zero-downtime revision switch with smoke test and auto-rollback |
| `infra/flash-sale-mode.sh` | `on` = pre-warm (min 2 replicas, DB started) · `off` = scale to zero, stop DB |
| `infra/teardown.sh` | Deletes everything |
| `load-test/flash-sale.js` | k6 spike test (p95 < 2 s threshold) |
| `frontend/` | Static storefront |

## Run locally

```bash
# Option A – no Docker, in-memory H2 databases
mvn verify                                    # build + tests + coverage + complexity gate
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
