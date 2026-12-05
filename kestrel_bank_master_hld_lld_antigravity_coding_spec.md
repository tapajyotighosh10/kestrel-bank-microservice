# Kestrel Bank — Fintech Microservices Banking Platform
**Master Architecture, LLD, API Contract & AI Agent Coding Specification**

> **Instructions for AntiGravity / AI Coding Agents:**  
> This document is the single source of truth for building the **Kestrel Bank** backend microservices in **Java 21 & Spring Boot 4.2.0**. Follow the **Coding Standards** in Section 7 strictly. Keep implementations clean, modular, and easy for a developer to read and learn from—avoid over-engineering or unnecessary abstractions.

---

## 1. Tech Stack & Infrastructure Overview

| Layer | Technology |
| :--- | :--- |
| **Language & Framework** | Java 21, Spring Boot 4.2.0, Spring Cloud 2026.0.0 |
| **Service Discovery & Routing** | Netflix Eureka (`:8761`), Spring Cloud API Gateway (`:9000`) |
| **Synchronous Comms** | Spring Cloud OpenFeign + Resilience4j Circuit Breaker |
| **Asynchronous Comms** | Apache Kafka, Kafka Streams |
| **Database** | PostgreSQL (AWS RDS) — Database-per-Service pattern |
| **Cloud (AWS)** | RDS, S3 (KYC Docs), Secrets Manager, ECR, ECS (Fargate), SNS, SQS |
| **CI/CD** | Jenkins (`Jenkinsfile`), Docker, Maven |
| **Frontend** | React JS (communicates exclusively with API Gateway `:9000`) |

---

## 2. High-Level Design (HLD) & Service Topology

```text
                       [ React JS Frontend ]
                                 |
                                 v
                  [ AWS ALB / API Gateway (:9000) ] <---> [ Eureka Registry (:8761) ]
                                 |
       +------------+------------+------------+------------+------------+
       |            |            |            |            |            |
       v            v            v            v            v            v
  [User :9001] [Card :9002] [Account :9003] [Payment :9004] [Loan :9005] [Notification :9006]
       |            |            |            |            |            |
       v            v            v            v            v            v
   (RDS: user)  (RDS: card) (RDS: account) (RDS: payment) (RDS: loan) (RDS: notif)
       |                                      |                         ^
       v                                      v                         |
   [AWS S3]                     +---> [ Apache Kafka Cluster ] ---------+
  (KYC Docs)                    |             |
                                |             v
                                |    [ Kafka Streams App ]
                                |  (Fraud Alerts & Spending
                                |     Analytics Read-Model)
                                |
                                v
                       [ AWS SQS / SNS ]
                  (DLQ & Email/SMS Dispatch)
```

### Microservices Port & Responsibility Matrix

| Service Name | Port | Database | Core Responsibility | Key Patterns |
| :--- | :--- | :--- | :--- | :--- |
| **Service Registry** | `8761` | None | Netflix Eureka service discovery | Service Registry |
| **API Gateway** | `9000` | None | Routing, JWT auth, rate limiting, CORS | API Gateway, Circuit Breaker |
| **User Service** | `9001` | `user_db` | Auth, JWT, User Profile, KYC (S3), 2FA | REST, S3 Integration |
| **Card Service** | `9002` | `card_db` | Virtual/Physical cards, freeze, limits, channels | OpenFeign, Kafka Producer |
| **Account Service** | `9003` | `account_db` | Accounts, balances, ledger, dashboard summary | CQRS, Saga Participant |
| **Payment Service** | `9004` | `payment_db` | IMPS/NEFT/UPI transfers, beneficiaries | Saga Orchestrator, Idempotency |
| **Loan Service** | `9005` | `loan_db` | EMI calculator, loan applications, repayments | OpenFeign, Kafka Producer |
| **Notification Service** | `9006` | `notif_db` | Kafka event consumer, SSE live alerts, AWS SNS | Event-Driven, SSE |

---

## 3. Low-Level Design (LLD): PostgreSQL Database Schemas

> **Mandatory Rule:** Use `NUMERIC(15, 2)` in PostgreSQL and `java.math.BigDecimal` in Java for all monetary values. Never use `Double` or `Float`.

### 3.1 User Service (`user_db`)
```sql
CREATE TABLE users (
    id                UUID PRIMARY KEY,
    customer_id       VARCHAR(20) UNIQUE NOT NULL, -- e.g. KSTL-CIF-104892
    full_name         VARCHAR(100) NOT NULL,
    email             VARCHAR(120) UNIQUE NOT NULL,
    phone             VARCHAR(15) UNIQUE NOT NULL,
    date_of_birth     DATE NOT NULL,
    pan_number        VARCHAR(10) UNIQUE NOT NULL, -- Masked in API responses
    address_line      VARCHAR(255) NOT NULL,
    city              VARCHAR(80) NOT NULL,
    state             VARCHAR(80) NOT NULL,
    pin_code          VARCHAR(6) NOT NULL,
    occupation        VARCHAR(30) NOT NULL, -- SALARIED, SELF_EMPLOYED, BUSINESS, STUDENT
    income_bracket    VARCHAR(30) NOT NULL, -- BELOW_5L, FROM_5L_TO_10L, FROM_10L_TO_25L, ABOVE_25L
    password_hash     VARCHAR(255) NOT NULL,
    kyc_status        VARCHAR(20) NOT NULL DEFAULT 'PENDING', -- PENDING, VERIFIED, REJECTED
    kyc_doc_s3_key    VARCHAR(255),
    two_fa_enabled    BOOLEAN NOT NULL DEFAULT FALSE,
    terms_accepted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at        TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
```

### 3.2 Account Service (`account_db`) — CQRS Write & Read Tables
```sql
CREATE TABLE accounts (
    id              UUID PRIMARY KEY,
    user_id         UUID NOT NULL,
    nickname        VARCHAR(100) NOT NULL, -- e.g. Primary Savings Account
    account_number  VARCHAR(20) UNIQUE NOT NULL,
    ifsc_code       VARCHAR(11) NOT NULL,
    account_type    VARCHAR(20) NOT NULL, -- SAVINGS, CURRENT, FD
    interest_rate   NUMERIC(5, 2) NOT NULL DEFAULT 3.50, -- 3.50% (SAVINGS), 0.00% (CURRENT), 7.25% (FD)
    balance         NUMERIC(15, 2) NOT NULL CHECK (balance >= 0),
    status          VARCHAR(20) NOT NULL DEFAULT 'ACTIVE', -- ACTIVE, FROZEN, CLOSED
    version         BIGINT NOT NULL DEFAULT 0, -- JPA @Version for optimistic locking
    created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_accounts_user_id ON accounts(user_id);

CREATE TABLE ledger_entries (
    id              UUID PRIMARY KEY,
    account_id      UUID NOT NULL REFERENCES accounts(id),
    transaction_ref UUID NOT NULL,
    entry_type      VARCHAR(10) NOT NULL, -- DEBIT, CREDIT
    payment_mode    VARCHAR(20),          -- IMPS, NEFT, UPI, CARD, DEPOSIT
    status          VARCHAR(20) NOT NULL DEFAULT 'COMPLETED', -- COMPLETED, PENDING, FAILED
    amount          NUMERIC(15, 2) NOT NULL,
    balance_after   NUMERIC(15, 2) NOT NULL,
    category        VARCHAR(50),
    description     VARCHAR(255),
    created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_ledger_account_id ON ledger_entries(account_id);
```

### 3.3 Card Service (`card_db`)
```sql
CREATE TABLE cards (
    id              UUID PRIMARY KEY,
    user_id         UUID NOT NULL,
    account_id      UUID NOT NULL,
    card_name       VARCHAR(80) NOT NULL,  -- e.g. Kestrel Metal Debit
    card_number_enc VARCHAR(255) NOT NULL, -- AES-256 encrypted
    cvv_enc         VARCHAR(255) NOT NULL, -- AES-256 encrypted
    last_four       CHAR(4) NOT NULL,
    expiry_date     CHAR(5) NOT NULL,      -- MM/YY
    card_type       VARCHAR(20) NOT NULL,  -- VIRTUAL, PHYSICAL
    card_category   VARCHAR(20) NOT NULL DEFAULT 'DEBIT', -- DEBIT, CREDIT
    network         VARCHAR(20) NOT NULL,  -- VISA, RUPAY, MASTERCARD
    daily_limit     NUMERIC(12, 2) NOT NULL DEFAULT 150000.00, -- Range: 10,000 - 3,00,000
    spent_today     NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    is_frozen       BOOLEAN NOT NULL DEFAULT FALSE,
    channels_json   JSONB NOT NULL DEFAULT '{"atm":true,"online":true,"contactless":true,"intl":false}',
    created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
```

### 3.4 Payment Service (`payment_db`)
```sql
CREATE TABLE payments (
    id                UUID PRIMARY KEY,
    idempotency_key   VARCHAR(64) UNIQUE NOT NULL,
    from_account_id   UUID NOT NULL,
    recipient_name    VARCHAR(100),
    to_account_number VARCHAR(30) NOT NULL,
    to_ifsc           VARCHAR(15),
    payment_mode      VARCHAR(10) NOT NULL, -- IMPS, NEFT, UPI
    amount            NUMERIC(15, 2) NOT NULL CHECK (amount > 0),
    remarks           VARCHAR(255),
    status            VARCHAR(20) NOT NULL, -- INITIATED, DEBITED, COMPLETED, FAILED
    failure_reason    VARCHAR(255),
    created_at        TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE beneficiaries (
    id              UUID PRIMARY KEY,
    user_id         UUID NOT NULL,
    name            VARCHAR(100) NOT NULL,
    bank_name       VARCHAR(100),
    account_number  VARCHAR(30),
    ifsc_code       VARCHAR(15),
    upi_id          VARCHAR(100),
    created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
```

### 3.5 Loan Service (`loan_db`)
```sql
CREATE TABLE loans (
    id                UUID PRIMARY KEY,
    loan_ref          VARCHAR(30) UNIQUE NOT NULL, -- e.g. LN-KSTL-88901
    user_id           UUID NOT NULL,
    account_id        UUID NOT NULL,
    loan_name         VARCHAR(100) NOT NULL, -- e.g. Home Mortgage Loan
    loan_type         VARCHAR(30) NOT NULL, -- PERSONAL, HOME, HOME_RENOVATION, VEHICLE, EDUCATION, CREDIT_LINE
    principal_amount  NUMERIC(15, 2) NOT NULL,
    interest_rate     NUMERIC(5, 2) NOT NULL,
    tenure_months     INT NOT NULL,
    emi_amount        NUMERIC(15, 2) NOT NULL,
    repaid_amount     NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    remaining_balance NUMERIC(15, 2) NOT NULL,
    next_emi_due      DATE,
    status            VARCHAR(20) NOT NULL DEFAULT 'APPLIED', -- APPLIED, APPROVED, ACTIVE, CLOSED
    created_at        TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
```

### 3.6 Notification Service (`notif_db`)
```sql
CREATE TABLE notifications (
    id          UUID PRIMARY KEY,
    user_id     UUID NOT NULL,
    event_type  VARCHAR(50) NOT NULL,
    title       VARCHAR(120) NOT NULL,
    message     TEXT NOT NULL,
    is_read     BOOLEAN NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
```

---

## 4. REST API Contracts (Base URL: `http://localhost:9000/api/v1`)

### Standard Response Envelope
All endpoints MUST return this unified wrapper:
```json
{
  "success": true,
  "message": "Operation successful",
  "data": {},
  "timestamp": "2026-12-04T13:15:00Z"
}
```

### 4.1 User Service (`:9001`)
* `POST /auth/register` — Request: `{ fullName, email, phone, dateOfBirth, password, panNumber, addressLine, city, state, pinCode, occupation, incomeBracket, acceptedTerms }` → `201 Created` (assigns `KSTL-CIF-XXXXXX` & masks PAN)
* `POST /auth/login` — Request: `{ email, password }` → `200 OK` `{ accessToken, refreshToken, user }`
* `GET /users/me` — Returns logged-in user profile & KYC status.
* `POST /users/kyc` — Multipart file upload (stored in AWS S3), updates `kyc_status`.
* `PATCH /users/security/2fa` — Request: `{ enabled: true }`.
* `GET /internal/users/{userId}` — Internal OpenFeign endpoint returning `{ userId, kycStatus, email }`.

### 4.2 Account Service (`:9003`)
* `POST /accounts` — Request: `{ nickname: "Primary Savings Account", accountType: "SAVINGS", initialDeposit: 10000.00 }` → `201 Created`
* `POST /accounts/{id}/deposit` — Request: `{ amount: 25000.00 }` (`Add Funds` modal, min `100.00`) → `200 OK`
* `GET /accounts` — Returns list of user accounts (masked numbers, `nickname`, `interestRate`).
* `GET /accounts/{id}/reveal` — Returns unmasked account number & IFSC.
* `GET /accounts/dashboard/summary` — **CQRS Read Model**: Returns `{ netBalance, totalIncome, totalExpense, monthlyChartData: [...] }`.
* `GET /accounts/{id}/ledger?type=DEBIT&search=UPI&page=0&size=20` — Paginated ledger.
* `GET /internal/accounts/{id}/balance-check?amount=2500.00` — Internal OpenFeign check.

### 4.3 Card Service (`:9002`)
* `GET /cards` — List user's cards (masked number & CVV, `cardName`, `cardCategory`, `spentToday`).
* `GET /cards/{cardId}/reveal` — Returns unmasked card number, expiry, and CVV (`Reveal Details`).
* `POST /cards/virtual` — Request: `{ accountId, cardName, cardCategory, network: "VISA", dailyLimit: 150000.00 }` → `201 Created`
* `PATCH /cards/{cardId}/freeze` — Request: `{ frozen: true }` → `200 OK`
* `PATCH /cards/{cardId}/limits` — Request: `{ dailyLimit: 150000.00 }` → `200 OK`
* `PATCH /cards/{cardId}/channels` — Request: `{ atm: true, online: true, contactless: true, intl: false }` → `200 OK`

### 4.4 Payment Service (`:9004`)
* `POST /payments/transfer`
  * **Headers:** `Idempotency-Key: <UUID>`
  * **Request:**
    ```json
    {
      "fromAccountId": "a1b2c3d4-e5f6-7890-abcd-1234567890ab",
      "recipientName": "Priya Nair",
      "toAccountNumber": "987654321098",
      "toIfsc": "HDFC0000123",
      "paymentMode": "IMPS",
      "amount": 2500.00,
      "remarks": "Rent"
    }
    ```
  * **Response (`202 Accepted`):** `{ transactionId, status: "INITIATED", amount: 2500.00 }`
* `GET /payments/{txnId}` — Poll transfer status.
* `GET /beneficiaries` | `POST /beneficiaries` | `DELETE /beneficiaries/{id}`

### 4.5 Loan Service (`:9005`)
* `POST /loans/calculate-emi` — Request: `{ principal, interestRate, tenureMonths }` → `{ emi, totalInterest, totalPayable }`
* `POST /loans/apply` — Request: `{ accountId, loanType, principal, interestRate, tenureMonths }` → `201 Created`
* `GET /loans` — List active loans.

### 4.6 Notification Service (`:9006`)
* `GET /notifications?unreadOnly=false` — List notifications.
* `PATCH /notifications/{id}/read` | `PATCH /notifications/read-all`
* `GET /notifications/stream` — Server-Sent Events (`text/event-stream`) for live UI updates.

---

## 5. Apache Kafka & Kafka Streams Architecture

### 5.1 Kafka Topics & Event Contracts

| Topic Name | Partitions | Producer | Consumers | Event Payload |
| :--- | :--- | :--- | :--- | :--- |
| `payment.initiated` | 3 | Payment Service | Account Service | `{ transactionId, fromAccountId, amount, userId }` |
| `payment.debited` | 3 | Account Service | Payment Service | `{ transactionId, fromAccountId, amount, status }` |
| `payment.completed` | 3 | Payment Service | Notification, Kafka Streams | `{ transactionId, userId, fromAccountId, amount, mode, timestamp }` |
| `payment.failed` | 3 | Account / Payment | Payment, Notification | `{ transactionId, userId, reason }` |
| `card.status.changed` | 3 | Card Service | Notification Service | `{ cardId, userId, lastFour, frozen }` |
| `loan.status.updated` | 3 | Loan Service | Account, Notification | `{ loanId, userId, accountId, amount, status }` |
| `loan.emi.reminder` | 3 | Loan Service | Notification Service | `{ loanId, loanRef, userId, emiAmount, dueDate }` |
| `user.security.audit` | 3 | User Service | Notification Service | `{ userId, event, twoFaEnabled, timestamp }` |
| `fraud.alerts` | 3 | Kafka Streams | Notification Service, AWS SQS | `{ userId, accountId, amount, ruleTriggered, timestamp }` |

### 5.2 Transfer Saga Flow (Choreography)
1. **Payment Service** validates `idempotency_key`, saves `payments` row as `INITIATED`, and publishes to `payment.initiated`.
2. **Account Service** consumes `payment.initiated`, debits `accounts` inside `@Transactional` (using optimistic locking `@Version`), inserts `ledger_entries`, and publishes `payment.debited`.
   * *If insufficient balance:* publishes `payment.failed`.
3. **Payment Service** consumes `payment.debited`, updates status to `COMPLETED`, and publishes `payment.completed`.
4. **Notification Service** consumes `payment.completed` (or `payment.failed`), saves to `notif_db`, pushes via SSE, and dispatches to AWS SNS.

### 5.3 Kafka Streams Topologies
1. **Real-Time Fraud Detection:** Stream `payment.completed` → filter transactions `> ₹50,000` OR windowed count `> 3 transfers in 5 minutes` → sink to `fraud.alerts`.
2. **CQRS Spending Analytics:** Stream `payment.completed` → group by `accountId` → aggregate into a `KTable` for instant dashboard totals.

---

## 6. AWS Cloud & Jenkins CI/CD Pipeline

### AWS Integration Guidelines
* **Secrets Manager:** Load DB passwords & JWT secrets using `spring-cloud-aws-starter-secrets-manager`. Never commit secrets to Git.
* **S3:** User Service uploads KYC documents to bucket `kestrel-bank-kyc-docs` using AWS SDK v2 (`S3Client`).
* **ECR & ECS:** Each microservice has a multi-stage `Dockerfile` (Maven build → Eclipse Temurin 17 JRE Alpine).

### Standard `Jenkinsfile` (Per Microservice)
```groovy
pipeline {
    agent any
    environment {
        AWS_REGION  = 'ap-south-1'
        ECR_REPO    = '123456789012.dkr.ecr.ap-south-1.amazonaws.com/kestrel-service'
        ECS_CLUSTER = 'kestrel-bank-cluster'
        IMAGE_TAG   = "${BUILD_NUMBER}"
    }
    stages {
        stage('Checkout') { steps { checkout scm } }
        stage('Build & Unit Tests') { steps { sh './mvnw clean test package' } }
        stage('Docker Build & Push to ECR') {
            steps {
                sh """
                  aws ecr get-login-password --region ${AWS_REGION} | docker login --username AWS --password-stdin ${ECR_REPO}
                  docker build -t ${ECR_REPO}:${IMAGE_TAG} .
                  docker push ${ECR_REPO}:${IMAGE_TAG}
                """
            }
        }
        stage('Deploy to AWS ECS') {
            steps {
                sh "aws ecs update-service --cluster ${ECS_CLUSTER} --service ${JOB_NAME} --force-new-deployment --region ${AWS_REGION}"
            }
        }
    }
}
```

---

## 7. Coding Standards & Learning Guide (Mandatory for AntiGravity)

Every microservice MUST follow these exact rules so the codebase remains clean, consistent, and easy to learn from:

### 7.1 Standard Package Structure
```text
com.kestrelbank.<service>
 ├── config/          # KafkaConfig, FeignConfig, SecurityConfig, AwsConfig
 ├── controller/      # Thin REST controllers (validation & HTTP mapping only)
 ├── dto/             # Java 17 'record' classes (Request, Response, Events)
 ├── entity/          # JPA @Entity classes
 ├── exception/       # GlobalExceptionHandler (@RestControllerAdvice) & custom exceptions
 ├── client/          # OpenFeign interfaces + Resilience4j @CircuitBreaker fallbacks
 ├── kafka/           # Kafka Producers, Consumers, and Streams topologies
 ├── repository/      # Spring Data JPA repositories
 └── service/         # Business logic (@Transactional lives ONLY here)
```

### 7.2 10 Non-Negotiable Coding Rules
1. **Keep It Simple & Readable:** Prefer clear, explicit Java code over clever one-liners. Add brief comments explaining *why* a pattern (e.g., Saga step, Circuit Breaker, Optimistic Lock) is used.
2. **Use Java `record` for All DTOs & Kafka Events:** Never use mutable POJOs for request/response bodies or Kafka payloads.
3. **Never Expose `@Entity` in Controllers:** Always map `Entity` to `Response DTO` in the Service layer.
4. **Constructor Injection Only:** Use Lombok `@RequiredArgsConstructor` with `private final` fields. Never use `@Autowired` on fields.
5. **Financial Precision:** Always use `BigDecimal` with `RoundingMode.HALF_UP` for money and interest calculations.
6. **Input Validation:** Annotate all Request DTOs with Jakarta Bean Validation (`@NotNull`, `@Positive`, `@Email`, `@Size`) and use `@Valid` in controllers.
7. **Centralized Exception Handling:** Every service must have a `GlobalExceptionHandler` returning consistent HTTP status codes (`400`, `401`, `404`, `409`, `503`) wrapped in `ApiResponse`.
8. **Idempotency & Concurrency:** Payment endpoints must enforce `Idempotency-Key`. Balance updates must use JPA `@Version` (Optimistic Locking) inside `@Transactional`.
9. **Structured Logging:** Use SLF4J (`@Slf4j`) with clear context (`log.info("Debiting account={} amount={} txnId={}", ...)`). Never log passwords, JWTs, or full card numbers.
10. **Unit Testing:** Write clean JUnit 5 + Mockito unit tests for every Service class covering both happy paths and failure/rollback scenarios.

---

## 8. Additional Project Notes (Paste Google Site Details Here)
> *If you have custom business rules, additional endpoints, or specific requirements from your Google Site, paste them below before handing this file to AntiGravity.*