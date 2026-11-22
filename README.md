# Medical Journal System (Journalsystem)

A full-stack, FHIR-integrated electronic health record (EHR) and clinical messaging platform built for course **CM1007** at KTH Royal Institute of Technology.

The system combines a cloud-hosted **HAPI FHIR R4** server for standardized clinical records with a local **Spring Boot + MySQL** service for account security and internal patient-doctor communication, served through a modern **React + TypeScript** interface.

---

## 🏛️ System Architecture & Data Separation

The application follows a **dual-source architecture** that cleanly separates clinical truth from local application state:

```
┌────────────────────────────────────────────────────────┐
│                   React + Vite (Port 3000)             │
│        (Patient Dashboard & Doctor Clinical Portal)    │
└───────────────────────────┬────────────────────────────┘
                            │ HTTP / REST
┌───────────────────────────▼────────────────────────────┐
│              Spring Boot Backend (Port 8080)           │
│     (AuthFilter, ClinicalService, MessageService)      │
└─────────────┬────────────────────────────┬─────────────┘
              │                            │
   ca.uhn.fhir (HAPI Client)         Spring Data JPA (Hibernate)
              │                            │
┌─────────────▼──────────────┐  ┌──────────▼─────────────┐
│  HAPI FHIR R4 Cloud Server │  │   MySQL 8.4 Container   │
│  • Patient Demographics    │  │   • users (Accounts,    │
│  • Conditions (Diagnoses)  │  │     Roles, Password     │
│  • Observations & Notes    │  │     Hashes, fhirId)     │
│  • Encounters (Visits)     │  │   • messages (Threads,  │
│  • Tagged with Course Tag  │  │     Replies, Subjects)  │
└────────────────────────────┘  └────────────────────────┘
```

### 1. Data Ownership Decisions
| Domain | Source of Truth | Purpose & Rules |
|---|---|---|
| **Clinical Records** | HAPI FHIR R4 | Patient demographics, conditions, encounters, and clinical notes. Not stored in local database. |
| **User Identity & Roles** | MySQL (`users`) | Email, BCrypt password hash, system role (`PATIENT`, `DOCTOR`, `STAFF`), and linked `fhirId`. |
| **Secure Messaging** | MySQL (`messages`) | Internal clinical communication. Decoupled using UUIDs (`conversationId`, `senderId`, `recipientId`). |

### 2. Clinical Author Resolution & Custom Tagging
- When a doctor or nurse creates a clinical note or diagnosis, the backend stamps the FHIR resource with:
  - **Author Display**: Resolved dynamically from local MySQL (`firstName + " " + lastName`) into the FHIR `recorder` / `performer` element.
  - **Course Tag**: Stamped with `https://journal-app.kth.se/skassab` (`code: journalsystem`) to uniquely distinguish records authored by this application.

### 3. Role-Based Access Control (RBAC)
- **`PATIENT`**: Can only view their own demographics and clinical journal (403 on other patients' records). Can initiate messages only to clinical staff (`DOCTOR` / `STAFF`). Cannot create clinical diagnoses or progress notes.
- **`DOCTOR` & `STAFF`**: Can search and inspect any patient record. Can author new diagnoses and progress notes. Can reply to patient messages, but cannot initiate unsolicited message threads to patients.

---

## ✨ Features Implemented (Lab 1)

- [x] **Dual Lookup & Registration Flow:**
  - Verify identity against HAPI FHIR via Swedish Personnummer (`19710930-7905`) or Practitioner ID.
  - Sign up with email/password; automatically redirects to login card with confirmation banner.
- [x] **Patient Self-Service Portal:**
  - View personal demographics (personnummer, address, phone, marital status, language).
  - Lazy-loaded tabs for Diagnoses, Observations & Measurements, and Encounters.
  - Threaded communication inbox with instant reply box.
- [x] **Doctor & Clinical Staff Portal:**
  - Fast patient lookup by FHIR ID.
  - Complete journal overview with color-coded active/resolved badges.
  - Inline clinical action panel: create Conditions (diagnoses) and Observation progress notes with client-side zero-latency validation and server error banners.
- [x] **Decoupled Messaging System:**
  - Thread grouping via `conversationId`.
  - Automatic recipient flipping on replies with non-accumulating `"Sv: "` prefixing (`startsWith("Sv: ") ? original : "Sv: " + original`).
  - Batch SQL query (`findAllById(userIds)`) eliminating N+1 overhead during thread rendering.
- [x] **Multi-Container Docker Environment:**
  - Orchestrated via `docker-compose.yaml` (Frontend Nginx container, Spring Boot backend container, MySQL 8.4 container with health checks).

---

## 🛠️ Technology Stack

- **Backend:** Java 25, Spring Boot 4.1.2, Spring Data JPA, HAPI FHIR R4 Client 7.4.3, BCrypt
- **Frontend:** React 19, TypeScript, Vite, CSS Modules, Nginx (Alpine)
- **Database:** MySQL 8.4 (InnoDB, utf8mb4)
- **Testing:** JUnit 5, Mockito, Hurl 8.1.0 (End-to-End REST Scenario Testing)
- **Containerization:** Docker, Docker Compose

---

## 🚀 Getting Started

### Prerequisites
- [Docker & Docker Compose](https://www.docker.com/)
- [Java 21+](https://bell-sw.com/) and [Node.js 22+](https://nodejs.org/) (for local development outside Docker)
- [Hurl](https://hurl.dev/) (`brew install hurl` on macOS)

### Running with Docker Compose

To start all services:
```bash
docker compose up -d
```

| Service | URL | Description |
|---|---|---|
| **Frontend** | [http://localhost:3000](http://localhost:3000) | React UI served via Nginx |
| **Backend API** | [http://localhost:8080](http://localhost:8080) | Spring Boot REST API |
| **MySQL DB** | `localhost:3306` | Database (`journal`) |

> [!IMPORTANT]
> To rebuild the frontend and backend after making code changes **without wiping database data**, use:
> ```bash
> docker compose up -d --build --no-deps backend frontend
> ```

---

## 🧪 Testing Suite

The repository contains two independent, automated testing layers ensuring both domain logic correctness and end-to-end integration:

### 1. Unit Tests (JUnit 5 + Mockito)
Fast, in-memory unit tests validating all business logic, validation boundaries, and edge cases in ~0.5 seconds without needing an active FHIR connection:

```bash
./backend/mvnw -f backend/pom.xml test
```

- **`MessageServiceTest` (28 tests):** Authorization boundaries, recipient restrictions, subject length (150-char boundary), reply recipient swapping, prefix deduplication, and non-participant thread isolation.
- **`ClinicalServiceTest` (22 tests):** FHIR fluent API mocking, `ArgumentCaptor` verification of author stamping, custom course tags, demographic null safety, and quantity/component observation formatting.
- **Total:** **51 tests, 0 failures, 0 errors**.

---

### 2. Scenario Testing (Hurl)
End-to-end user story testing executing live HTTP requests against the running application:

```bash
# 1. Copy template and add your credentials once
cp hurl-tests/vars.env.example hurl-tests/vars.env

# 2. Run all scenario tests
hurl --variables-file hurl-tests/vars.env --test hurl-tests/scenarios/*.hurl
```

| Scenario File | Requests | Scope Verified |
|---|---|---|
| `01_auth_and_lookup.hurl` | 8 | FHIR lookup, login token capture, 404 on unknown ID, 401 on bad password/missing headers |
| `02_clinical_workflow.hurl` | 10 | Doctor reading journal, writing condition & clinical note, author tag validation, 403 on patient write attempt, 400 on blank diagnosis |
| `03_messaging_thread.hurl` | 11 | Recipient lookup, patient sending message, doctor checking inbox, replying with `"Sv: "`, 2-message thread verification, 403 on unauthorized access |
| **Total** | **29 requests** | **100% Pass in ~2.5s** |

---

## 📂 Repository Structure

```text
journal-system/
├── backend/
│   ├── src/main/java/com/saeed/backend/
│   │   ├── auth/          # User entity, login/signup controllers & service
│   │   ├── clinical/      # HAPI FHIR client service, clinical controller & DTOs
│   │   ├── common/        # AuthFilter, GlobalExceptionHandler, security context
│   │   └── message/       # Message entity, repository, service & controller
│   └── src/test/java/     # Comprehensive JUnit 5 + Mockito unit tests
├── frontend/
│   ├── src/
│   │   ├── api.ts         # Centralized typed fetch API client
│   │   ├── App.tsx        # Responsive React UI (Patient Dashboard, Doctor Portal)
│   │   └── App.css        # Clinical theme, responsive layout & tab styling
│   └── Dockerfile         # Multi-stage production build (Node builder -> Nginx)
├── hurl-tests/
│   ├── scenarios/         # Automated user story test files (.hurl)
│   ├── vars.env.example   # Variable template for scenario tests
│   └── vars.env           # Local test variables & secrets (git-ignored)
├── docker-compose.yaml    # Multi-container orchestration
└── README.md
```

---

## 🗺️ Roadmap & Upcoming Labs

- **Lab 1 (Current):** Monolith with HAPI FHIR R4 integration, RBAC, decoupled messaging, JUnit 5 suite, and Hurl scenario tests. *(Completed)*
- **Lab 2:** Split into microservices:
  - Node.js Image Annotation service with doctor drawing tools.
  - Reactive Quarkus Search service for fast patient/encounter lookups.
  - Kubernetes orchestration (`minikube` / `kind`).
- **Lab 3:** CI/CD pipeline in GitHub Actions, Keycloak OAuth2/OIDC integration, and Apache Kafka event streaming.
