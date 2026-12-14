# Medical Journal System (Journalsystem)

A cloud-deployed, microservices-based, FHIR-integrated electronic health record (EHR), clinical messaging, medical imaging, and reactive search platform built for course **CM1007** at KTH Royal Institute of Technology.

The system is composed of **five independent microservices** across two runtimes (Java 25 / Spring Boot 4 and Node.js 22 / TypeScript / Hono), secured with **Keycloak OAuth2/OIDC + JWT RBAC**, decoupled with **Apache Kafka** event streaming, and continuously tested & deployed to **KTH `cbhcloud`** via **GitHub Actions CI/CD**.

> Previous milestones are preserved at git tags `lab1-final` (monolith) and `lab2-final` (local `kind` microservices).

---

## Live Cloud Deployment (`cbhcloud`)

- **Application URL:** `https://skassab-frontend.app.cloud.cbh.kth.se`
- **Keycloak OIDC Realm:** `https://skassab-keycloak.app.cloud.cbh.kth.se/realms/journal`

---

## Architecture Overview

```text
                       Browser / Hurl Tests
                                │
             1. OIDC Login (PKCE) ──────────► Keycloak (skassab-keycloak)
                ◄── Signed RS256 JWT           (Realm: journal, MySQL-backed)
                                │
             2. HTTPS + Authorization: Bearer <JWT>
                                │
┌───────────────────────────────▼───────────────────────────────┐
│             frontend (React 19 + keycloak-js + Nginx)         │
│       Env-templated API Gateway (NGINX_ENVSUBST_FILTER)       │
└───┬──────────────┬───────────────┬──────────────┬─────────────┘
    │ /api/users   │ /api/clinical │ /api/messages│ /api/images      /api/search
    ▼              ▼               ▼              ▼                       ▼
┌─────────┐  ┌───────────┐  ┌────────────┐  ┌───────────┐          ┌────────────┐
│  user-  │  │ clinical- │  │  message-  │  │  image-   │          │  search-   │
│ service │  │  service  │  │  service   │  │  service  │          │  service   │
│  :8081  │  │   :8082   │  │   :8083    │  │   :8084   │          │   :8085    │
│ Spring  │  │  Spring   │  │   Spring   │  │  Node.js  │          │  Spring    │
│   MVC   │  │    MVC    │  │    MVC     │  │ TS + Hono │          │  WebFlux   │
└────┬────┘  └─────┬─────┘  └─────┬──────┘  └─────┬─────┘          └─────┬──────┘
     │             │              ▲               │                      │
     │ publish     │              │ consume       │                      │
     │ user-synced │              │ user-synced   │                      │
     ▼             │              │               │                      │
┌──────────────────┼──────────────┘               │                      │
│  Apache Kafka (KRaft, skassab-kafka:9092)       │                      │
│  Topic: user-synced (Event-Carried State)       │                      │
└──────────────────┼──────────────────────────────┘                      │
     │             │              │               │                      │
     ▼             │              ▼               ▼                      │
┌──────────────────┼──────────────┐       ┌───────────────┐              │
│   skassab-mysql  │   (MySQL 8.4)│       │skassab-image-db              │
│  • journal DB:   │              │       │  (MySQL 8.4)  │              │
│    users,        │              │       │  • images     │              │
│    messages,     │              │       │    MEDIUMBLOB │              │
│    message_users │              │       └───────────────┘              │
│  • keycloak DB   │              │                                      │
└──────────────────┼──────────────┘                                      │
                   ▼                                                     ▼
          ┌────────────────────────────────────────────────────────────────┐
          │         HAPI FHIR R4 Cloud Server (KTH cbhcloud)               │
          │  • Patient, Practitioner, Condition, Observation, Encounter    │
          └────────────────────────────────────────────────────────────────┘
```

### Service & Data Ownership

| Service | Port | Tech Stack | Storage / Upstream | Responsibility |
|---|---|---|---|---|
| **`user-service`** | `8081` | Java 25, Spring MVC, OAuth2 Resource Server, JPA, Spring Kafka | `skassab-mysql` (`users`) + Kafka producer (`user-synced`) | Syncs authenticated Keycloak users (`POST /api/users/sync`) and publishes `user-synced` events to Kafka |
| **`clinical-service`** | `8082` | Java 25, Spring MVC, OAuth2 Resource Server, HAPI R4 Client | HAPI FHIR R4 (stateless) | Identity lookup, patient demographics, journal reads, creating diagnoses & clinical notes |
| **`message-service`** | `8083` | Java 25, Spring MVC, OAuth2 Resource Server, JPA, Spring Kafka | `skassab-mysql` (`messages`, `message_users`) + Kafka consumer | Threaded patient–staff messaging backed by local `message_users` read projection synced via Kafka (zero REST calls to `user-service`) |
| **`image-service`** | `8084` | Node.js 22, TypeScript, Hono, `jose` JWKS, `mysql2` | Dedicated `skassab-image-db` (`images`, `MEDIUMBLOB`) | Upload, metadata listing, binary download, immutable originals + linked edited copies |
| **`search-service`** | `8085` | Java 25, Spring WebFlux (Netty), Reactive OAuth2 Resource Server, `WebClient` | HAPI FHIR R4 (stateless, non-blocking) | Reactive search by patient name/condition (`Mono.zip`), practitioners, doctor patients & encounters with `.expand()` pagination |
| **`frontend`** | `80` (`8080` local) | React 19, TypeScript, Vite, `keycloak-js`, Nginx | Reverse proxy to all 5 services | SPA UI (Keycloak OIDC PKCE login, Patient & Doctor portals, canvas image editor, reactive search) + path-based gateway |

---

## Lab 3: DevOps, Security & Event Streaming

### 1. Automated CI/CD Pipeline ([`.github/workflows/ci-cd.yaml`](.github/workflows/ci-cd.yaml))
Every push to `master` triggers a 3-stage GitHub Actions pipeline:
1. **`test-java`:** Runs `./mvnw test` across `search`, `user`, `message`, and `clinical` on Java 25 with Maven dependency caching.
2. **`test-node`:** Runs `npm ci && npm test` in `services/image` and `npm ci && npm run build` in `frontend` on Node.js 22.
3. **`deploy` (`needs: [test-java, test-node]`):** Only if **all** unit tests and builds pass, a 6-service matrix job builds each Docker image and pushes it to `registry.cloud.cbh.kth.se`, triggering automatic rolling updates on `cbhcloud`.

### 2. Keycloak OAuth2 / OIDC & JWT RBAC
- **External Identity Provider:** Deployed `quay.io/keycloak/keycloak:26.0` on `cbhcloud` (backed by a dedicated `keycloak` MySQL database) with realm `journal`, SPA client `journal-frontend` (PKCE `S256`), custom `fhirId` protocol mapper, and realm roles `PATIENT`, `DOCTOR`, `STAFF`.
- **Zero-Trust Microservice Validation:** Every backend microservice independently verifies the `Authorization: Bearer <JWT>` signature (RS256 via Keycloak JWKS), expiration, and issuer (`iss`), and maps `realm_access.roles` to application roles:
  - **Spring MVC services (`user`, `clinical`, `message`):** `spring-boot-starter-oauth2-resource-server` + stateless `SecurityFilterChain` + `@AuthenticationPrincipal Jwt`.
  - **Reactive WebFlux (`search`):** `@EnableWebFluxSecurity` + `SecurityWebFilterChain` + `ReactiveJwtAuthenticationConverterAdapter` enforcing `hasAnyRole("DOCTOR", "STAFF")` on `/api/search/**`.
  - **Node.js / Hono (`image`):** `jose` (`createRemoteJWKSet` + `jwtVerify`) in Hono auth middleware with injectable `TokenVerifier` for offline unit testing.
- **Object-Level Ownership Checks:** Patients can only access their own `fhirId` clinical records/images and message conversations where they are a participant (`403 Forbidden` otherwise).

### 3. Apache Kafka Event Streaming (Higher Grade)
- **Single-Node KRaft Broker:** Deployed `apache/kafka:3.9.0` (`skassab-kafka:9092`, combined `broker,controller` mode—no Zookeeper) as a private service on `cbhcloud`.
- **REST $\rightarrow$ Kafka Replacement (Event-Carried State Transfer):**
  - Previously, `message-service` made synchronous HTTP calls to `user-service` (`GET /api/users/{id}` and `GET /api/users/recipients`) via `UserClient`.
  - Now, `user-service` (`UserEventPublisher`) publishes a JSON event to topic **`user-synced`** (keyed by `userId`) whenever a user logs in and syncs (`POST /api/users/sync`).
  - `message-service` (`UserEventConsumer`, `@KafkaListener(topics = "user-synced", groupId = "message-service")`) pulls events from Kafka and idempotently upserts its local `message_users` table.
  - `UserClient` and all synchronous REST calls between `message-service` and `user-service` have been completely removed—messaging remains fully functional even if `user-service` is unavailable.

---

## Testing Suite

### 1. Unit Tests (82 tests across all 5 services — run in GitHub Actions)

```bash
(cd services/user && ./mvnw test)       # 8 tests (UserServiceTest + UserEventPublisherTest)
(cd services/clinical && ./mvnw test)   # 23 tests (ClinicalApplicationTests + ClinicalServiceTest)
(cd services/message && ./mvnw test)    # 28 tests (MessageServiceTest + UserEventConsumerTest)
(cd services/search && ./mvnw test)     # 6 tests (SearchApplicationTests + Reactor StepVerifier)
(cd services/image && npm test)         # 17 tests (Node test runner + Hono app.request() + JWT auth)
```

### 2. End-to-End Scenario Tests (Hurl with Live Keycloak JWTs)

```bash
# Copy template once and fill in Keycloak demo credentials
cp hurl-tests/vars.env.example hurl-tests/vars.env

# Run all 5 user story scenarios against cbhcloud (or local host)
hurl --test --variables-file hurl-tests/vars.env hurl-tests/scenarios/*.hurl
```

| Scenario File | User Story Verified |
|---|---|
| `01_auth_and_lookup.hurl` | FHIR identity lookup, Keycloak token issuance & `POST /api/users/sync`, `404` unknown ID, `401` invalid credentials / missing JWT |
| `02_clinical_workflow.hurl` | Doctor reads patient demographics & journal, authors diagnosis & progress note, `403` patient write & cross-patient access, `400` blank diagnosis |
| `03_messaging_thread.hurl` | Keycloak sync $\rightarrow$ Kafka `user-synced` $\rightarrow$ `message_users` recipients lookup, patient sends message, doctor inbox & `"Sv: "` reply, thread check, `403`/`401`/`400` security checks |
| `04_image_workflow.hurl` | Doctor uploads original PNG & linked edited copy (`originalImageId`), patient lists & downloads own binary, `401`/`403`/`400` checks |
| `05_search_workflow.hurl` | Reactive patient search (name, condition, concurrent `Mono.zip`), practitioner lookup capture $\rightarrow$ doctor's patients & dated encounters, `401`/`403`/`400` |

---

## Local Development (`kind` / Docker Compose)

Both local Kubernetes (`k8s/`) and Docker Compose (`docker-compose.yaml`) are supported. `frontend/nginx.conf` uses `envsubst` (`NGINX_ENVSUBST_FILTER=_SERVICE_URL$`) with local defaults in `frontend/Dockerfile` and `cbhcloud` overrides in production.

```bash
# Docker Compose
docker compose up -d --build

# Or local kind cluster (see k8s/ manifests)
kind create cluster --name journal-cluster --config k8s/kind-config.yaml
```

---

## Repository Structure

```text
journal-system/
├── .github/workflows/ci-cd.yaml    # Automated CI/CD (Java & Node tests -> 6-image matrix deploy)
├── services/
│   ├── user/                       # Spring MVC + Keycloak JWT + MySQL + Kafka Producer (8081)
│   ├── clinical/                   # Spring MVC + Keycloak JWT + HAPI FHIR R4 (8082)
│   ├── message/                    # Spring MVC + Keycloak JWT + MySQL + Kafka Consumer (8083)
│   ├── image/                      # Node.js + Hono + jose JWKS + dedicated MySQL (8084)
│   └── search/                     # Spring WebFlux + Reactive JWT + WebClient (8085)
├── frontend/
│   ├── src/
│   │   ├── keycloak.ts             # keycloak-js OIDC PKCE init singleton
│   │   ├── api.ts                  # Bearer-token API client + user sync + image blob cache
│   │   ├── App.tsx                 # Patient Dashboard & Doctor Clinical Portal
│   │   ├── PatientImagesSection.tsx # Lazy-loaded image gallery & upload UI
│   │   ├── ImageEditorModal.tsx    # Pure HTML5 canvas editor (draw, text, crop)
│   │   └── SearchSection.tsx       # Reactive search UI for clinical staff
│   ├── nginx.conf                  # Parameterized SPA & API gateway template
│   └── Dockerfile
├── k8s/                            # Local kind Kubernetes manifests
├── hurl-tests/                     # 5 E2E Hurl scenarios (Keycloak JWTs) + PNG fixture
├── docker-compose.yaml
└── README.md
```

---

## Course Milestones

- **Lab 1 (`lab1-final`):** Monolith with HAPI FHIR R4 integration, RBAC, messaging, unit & Hurl tests. *(Completed)*
- **Lab 2 (`lab2-final`):** 5 microservices (including Node/Hono image service + canvas editor and reactive Spring WebFlux search service), local Kubernetes (`kind`), and 5 end-to-end Hurl scenarios. *(Completed)*
- **Lab 3:** GitHub Actions CI/CD, KTH `cbhcloud` deployment, Keycloak OAuth2/OIDC + JWT RBAC across all services, and Apache Kafka event streaming (`user-synced`). *(Completed)*
