# Mini Wallet API (`wallet-api`)

Spring Boot 4 (Java 21) layered-architecture backend for the Mini Wallet exercise (Level 1 + Level 2).

## Prerequisites
- **Java 21**
- **Maven** (or the included `./mvnw` / `mvnw.cmd` wrapper)
- **PostgreSQL 16+** (or **Docker** + **Docker Compose** to run with one command)

## Environment Variables
Copy `.env.example` to `.env` if you want to override defaults:
```bash
cp .env.example .env
```
| Variable | Default | Description |
| --- | --- | --- |
| `PORT` | `8080` | HTTP server port |
| `POSTGRES_DB` | `miniwallet` | PostgreSQL database name (used by Docker Compose) |
| `DB_URL` | `jdbc:postgresql://localhost:5432/miniwallet` | JDBC URL |
| `DB_USERNAME` | `postgres` | Database username |
| `DB_PASSWORD` | `postgres` | Database password |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173,http://localhost:3000` | Comma-separated allowed frontend origins |

## Run with One Command (Docker Compose)
```bash
docker compose up --build
```
The API will be available at `http://localhost:8080`.

## Run Locally (Without Docker)
1. Start a PostgreSQL database named `miniwallet` (or set `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`).
2. Start the application:
```bash
./mvnw spring-boot:run
```
On Windows PowerShell:
```powershell
.\mvnw.cmd spring-boot:run
```

## Run Tests
The test suite uses an in-memory H2 database in PostgreSQL compatibility mode, so no external database is needed:
```bash
./mvnw test
```
On Windows PowerShell:
```powershell
.\mvnw.cmd test
```

## API Endpoints
- `POST /api/wallets` — Create wallet (`username`, `fullName`)
- `GET /api/wallets` — List all wallets
- `GET /api/wallets/{id}` — Get wallet by ID
- `GET /api/wallets/by-username/{username}` — Get wallet by username
- `POST /api/wallets/{id}/fund` — Fund wallet (requires `Idempotency-Key` header)
- `POST /api/wallets/{id}/debit` — Debit wallet (`amount`, `merchant`, `cardLast4`, optional `description`; requires `Idempotency-Key` header)
- `POST /api/wallets/{id}/transfer` — Transfer to another wallet (`targetWalletId`, `amount`, optional `description`; requires `Idempotency-Key` header)
- `GET /api/wallets/{id}/transactions?page=0&size=20` — Paginated transaction history, newest first
- `GET /api/wallets/{id}/reconcile` — Reconcile stored balance against transaction ledger
