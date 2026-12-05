# Medical Journal System (Journalsystem)

A microservices-based, FHIR-integrated electronic health record (EHR), clinical messaging, medical imaging, and reactive search platform built for course **CM1007** at KTH Royal Institute of Technology.

The system is composed of **five independent microservices** across two runtimes (Java/Spring and Node.js/TypeScript) behind an **Nginx API gateway & React SPA**, running on a **local Kubernetes (`kind`)** cluster (with Docker Compose also supported for local development).

> The original Lab 1 monolith is preserved at git tag `lab1-final`.

---

## Architecture Overview

```text
                       Browser / Hurl Tests
                                │
                    http://localhost:8080
             (kind hostPort 8080 -> NodePort 30080)
                                │
┌───────────────────────────────▼───────────────────────────────┐
│             frontend (React + Vite + Nginx Gateway)           │
│                     ClusterIP / NodePort :80                  │
└───┬──────────────┬───────────────┬──────────────┬─────────────┘
    │              │               │              │
    │ /api/auth    │ /api/clinical │ /api/messages│ /api/images      /api/search
    │ /api/users   │               │              │                       │
    ▼              ▼               ▼              ▼                       ▼
┌─────────┐  ┌───────────┐  ┌────────────┐  ┌───────────┐          ┌────────────┐
│  user-  │  │ clinical- │  │  message-  │  │  image-   │          │  search-   │
│ service │  │  service  │  │  service   │  │  service  │          │  service   │
│  :8081  │◄─┤   :8082   │  │   :8083    │  │   :8084   │          │   :8085    │
│ Spring  │  │  Spring   │  │   Spring   │  │  Node.js  │          │  Spring    │
│   MVC   │  │    MVC    │  │    MVC     │  │ TS + Hono │          │  WebFlux   │
└────┬────┘  └─────┬─────┘  └─────┬──────┘  └─────┬─────┘          └─────┬──────┘
     │             │              │               │                      │
     │             │       (HTTP lookup           │                      │
     │             │       to user-service)       │                      │
     ▼             │              ▼               ▼                      │
┌──────────────────┼──────────────┐       ┌───────────────┐              │
│   mysql-service  │   (MySQL 8.4)│       │image-db-service              │
│  • users         │   PVC: 1Gi   │       │  (MySQL 8.4)  │              │
│  • messages      │              │       │  • images     │              │
└──────────────────┼──────────────┘       │    MEDIUMBLOB │              │
                   │                      │  PVC: 1Gi     │              │
                   ▼                      └───────────────┘              ▼
          ┌────────────────────────────────────────────────────────────────┐
          │         HAPI FHIR R4 Cloud Server (KTH cbhcloud)               │
          │  • Patient, Practitioner, Condition, Observation, Encounter    │
          └────────────────────────────────────────────────────────────────┘
```

### Service & Data Ownership

| Service | Port | Tech Stack | Storage / Upstream | Responsibility |
|---|---|---|---|---|
| **`user-service`** | `8081` | Java 25, Spring MVC, JPA, BCrypt | `mysql-service` (`users`) | Signup, login, roles (`PATIENT`, `DOCTOR`, `STAFF`), recipient & user lookup |
| **`clinical-service`** | `8082` | Java 25, Spring MVC, HAPI R4 Client | HAPI FHIR R4 (stateless) | Identity lookup, patient demographics, journal reads, creating diagnoses & notes |
| **`message-service`** | `8083` | Java 25, Spring MVC, JPA | `mysql-service` (`messages`) + `user-service` HTTP | Threaded patient-staff messaging with copied display names |
| **`image-service`** | `8084` | Node.js 22, TypeScript, Hono, `mysql2` | Dedicated `image-db-service` (`images`, `MEDIUMBLOB`) | Upload, metadata listing, binary download, immutable originals + linked edited copies |
| **`search-service`** | `8085` | Java 25, Spring WebFlux (Netty), `WebClient` | HAPI FHIR R4 (stateless, non-blocking) | Reactive search by patient name/condition (`Mono.zip`), practitioners, doctor patients & encounters with `expand` pagination |
| **`frontend`** | `80` (`8080` host) | React 19, TypeScript, Vite, Nginx | Reverse proxy to all 5 services | SPA UI (Patient & Doctor portals, canvas image editor, search) + path-based gateway |

### Security & Role-Based Access Control (RBAC)
Every backend service independently validates identity headers (`X-User-Id`, `X-User-Role`, `X-User-FhirId`, `X-User-Name`) in its own filter/middleware (`AuthFilter` in MVC, `AuthWebFilter` in WebFlux, `authMiddleware` in Hono):
- Missing or invalid headers $\rightarrow$ **`401 Unauthorized`** (only `/api/ping`, `/api/auth/*`, and `/api/clinical/lookup` are open).
- **`PATIENT`**: Views own demographics, journal, and own images only (`403` on other patients' records, image uploads, clinical writes, or search endpoints). Can initiate messages only to `DOCTOR`/`STAFF`.
- **`DOCTOR` & `STAFF`**: Full clinical read/write access, image upload & annotation (preserving original images), reactive search across patients/practitioners/encounters, and replying to patient message threads.

---

## Features Implemented (Lab 1 & Lab 2)

- [x] **5-Service Microservices Architecture:** Split monolith into `user`, `clinical`, and `message`, plus brand-new polyglot `image` (Node.js/TypeScript/Hono with its own decoupled MySQL database) and reactive `search` (Spring WebFlux/Netty).
- [x] **Reactive Non-Blocking Search (`search-service`):**
  - Uses Spring `WebClient` + Jackson 3 `JsonNode` directly against HAPI FHIR REST JSON (zero blocking HAPI `IGenericClient`, zero `.block()` calls).
  - Reactive pagination via Reactor `.expand(...)` + `.take(maxPages)` following FHIR `Bundle.link[relation="next"]`.
  - Concurrent `name + condition` intersection via `Mono.zip(...)`, FHIR `_include` joins (`Condition:subject`, `Encounter:subject`), `.distinct(...)` deduplication, and `502 Bad Gateway` mapping on upstream HAPI errors.
- [x] **Medical Image Service & Canvas Editor (`image-service` + Frontend):**
  - Decoupled MySQL 8.4 database (`MEDIUMBLOB` with strict `CHECK` constraints, `INT UNSIGNED`, self-referencing `original_image_id` FK, and `TIMESTAMP(3)`).
  - Metadata listing (`no SELECT *`) separated from on-demand binary `/file` download with session-scoped in-memory blob caching (cleared on logout).
  - Pure HTML5 `<canvas>` editor for doctors/staff: freehand drawing, draggable inline text boxes, crop tool, color/size controls, Undo/Reset, saving full-resolution PNGs as new linked copies without altering originals.
- [x] **Local Kubernetes Deployment (`kind`):**
  - Dedicated manifests under `k8s/` for all 8 workloads (2 MySQL databases with PVCs & `Recreate` strategy, 5 microservices with `/api/ping` readiness probes, and Nginx frontend exposed via NodePort `30080` $\rightarrow$ `localhost:8080`).
- [x] **Automated Unit & End-to-End Scenario Tests:**
  - 83 fast unit tests across all 5 services (JUnit 5 + Mockito, Reactor `StepVerifier`, Node `node:test`).
  - 5 Hurl end-to-end user story scenarios (52 requests) running through the gateway against Kubernetes.

---

## Getting Started

### Prerequisites
- [Docker](https://www.docker.com/) & Docker Compose
- [kind](https://kind.sigs.k8s.io/) & `kubectl` (for local Kubernetes)
- [Hurl](https://hurl.dev/) (`brew install hurl` on macOS) for end-to-end scenario tests
- Java 25 & Node.js 22+ (only needed for running unit tests or local dev outside Docker)

---

### Option 1: Local Kubernetes (`kind`) — Recommended

```bash
# 1. Create the kind cluster (maps localhost:8080 -> NodePort 30080)
kind create cluster --name journal-cluster --config k8s/kind-config.yaml

# 2. Build all local service images
docker compose build

# 3. Load images into the kind cluster
for img in user-service clinical-service message-service image-service search-service frontend; do
  kind load docker-image "journal-system-${img}:latest" --name journal-cluster
done

# 4. Apply secrets, PVCs, ConfigMap, and databases
kubectl apply -f k8s/config/mysql-secret.yaml
kubectl apply -f k8s/config/configmap.yaml
kubectl apply -f k8s/mysql-pvc.yaml
kubectl apply -f k8s/mysql.yaml

kubectl apply -f k8s/config/image-db-secret.yaml
kubectl apply -f k8s/image-db-pvc.yaml
kubectl apply -f k8s/image-db.yaml

# 5. Apply all 5 backend microservices
kubectl apply -f k8s/user-service.yaml
kubectl apply -f k8s/clinical-service.yaml
kubectl apply -f k8s/message-service.yaml
kubectl apply -f k8s/image-service.yaml
kubectl apply -f k8s/search-service.yaml

# 6. Apply frontend gateway once backend services are registered
kubectl apply -f k8s/frontend.yaml

# 7. Verify all 8 pods are 1/1 Running
kubectl get pods
```

Open **[http://localhost:8080](http://localhost:8080)** in your browser.

---

### Option 2: Docker Compose

```bash
docker compose up -d --build
```

| Service | Host Port |
|---|---|
| Frontend / API Gateway (Nginx) | [http://localhost:8080](http://localhost:8080) |
| `user-service` | `8081` |
| `clinical-service` | `8082` |
| `message-service` | `8083` |
| `image-service` | `8084` |
| `search-service` | `8085` |
| `journal-db` (MySQL) | `3306` |
| `journal-image-db` (MySQL) | `3307` |

---

## Testing Suite

### 1. Unit Tests (83 tests across all 5 services)

```bash
(cd services/user && ./mvnw test)
(cd services/clinical && ./mvnw test)
(cd services/message && ./mvnw test)
(cd services/search && ./mvnw test)     # Reactor StepVerifier + Mockito
(cd services/image && npm test)         # Node test runner + Hono app.request()
```

### 2. End-to-End Scenario Tests (Hurl — 52 requests)

```bash
# Copy template once and fill in credentials
cp hurl-tests/vars.env.example hurl-tests/vars.env

# Run all 5 user story scenarios against http://localhost:8080
hurl --test --variables-file hurl-tests/vars.env hurl-tests/scenarios/*.hurl
```

| Scenario File | Requests | User Story Verified |
|---|---|---|
| `01_auth_and_lookup.hurl` | 8 | FHIR identity lookup, login capture, `404` unknown ID, `401` bad password / missing headers |
| `02_clinical_workflow.hurl` | 10 | Doctor reads patient journal, authors diagnosis & progress note, course tag & author check, `403` patient write, `400` blank diagnosis |
| `03_messaging_thread.hurl` | 11 | Recipient lookup via `user-service`, patient sends message, doctor inbox & `"Sv: "` reply, thread verification, `403` isolation |
| `04_image_workflow.hurl` | 11 | Doctor uploads original PNG & linked edited copy (`originalImageId`), patient lists & downloads own binary, `401`/`403`/`400` checks |
| `05_search_workflow.hurl` | 12 | Reactive patient search (name, condition, concurrent `Mono.zip`), practitioner lookup capture $\rightarrow$ doctor's patients & dated encounters, `401`/`403`/`400` |
| **Total** | **52** | **100% Pass (~4.5s against local Kubernetes)** |

---

## Repository Structure

```text
journal-system/
├── services/
│   ├── user/               # Spring MVC + MySQL (8081)
│   ├── clinical/           # Spring MVC + HAPI FHIR R4 (8082)
│   ├── message/            # Spring MVC + MySQL + UserClient (8083)
│   ├── image/              # Node.js + TypeScript + Hono + dedicated MySQL (8084)
│   └── search/             # Spring WebFlux + WebClient + StepVerifier (8085)
├── frontend/
│   ├── src/
│   │   ├── api.ts                  # Typed API client + FormData & image blob cache
│   │   ├── App.tsx                 # Patient Dashboard & Doctor Clinical Portal
│   │   ├── PatientImagesSection.tsx # Lazy-loaded image gallery & upload UI
│   │   ├── ImageEditorModal.tsx    # Pure HTML5 canvas editor (draw, text, crop)
│   │   └── SearchSection.tsx       # Reactive search UI for clinical staff
│   ├── nginx.conf                  # SPA static server + API reverse proxy gateway
│   └── Dockerfile
├── k8s/
│   ├── kind-config.yaml            # 1-node kind cluster (host 8080 -> NodePort 30080)
│   ├── config/                     # Secrets & ConfigMap
│   ├── mysql-pvc.yaml / mysql.yaml
│   ├── image-db-pvc.yaml / image-db.yaml
│   ├── user-service.yaml / clinical-service.yaml / message-service.yaml
│   ├── image-service.yaml / search-service.yaml / frontend.yaml
├── hurl-tests/
│   ├── scenarios/                  # 5 automated Hurl user-story scenarios + PNG fixture
│   └── vars.env.example
├── docker-compose.yaml
└── README.md
```

---

## Roadmap

- **Lab 1:** Monolith with HAPI FHIR R4 integration, RBAC, messaging, unit & Hurl tests (`lab1-final`). *(Completed)*
- **Lab 2:** 5 microservices (including Node/Hono image service + canvas editor and reactive Spring WebFlux search service), local Kubernetes (`kind`), and 5 end-to-end Hurl scenarios. *(Completed)*
- **Lab 3:** Cloud deployment (cbhcloud), Keycloak OAuth2/OIDC authentication, CI/CD, and Kafka event streaming.
