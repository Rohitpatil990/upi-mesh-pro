from pathlib import Path

readme_text = '''<div align="center">

# 🛰️ UPI Mesh Pro
### *Offline-First · Mesh-Routed · End-to-End Encrypted · Production-Grade Fintech Infrastructure*

[![Java](https://img.shields.io/badge/Java-17-orange.svg)](https://www.oracle.com/java/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.5-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![React](https://img.shields.io/badge/React-18-blue.svg)](https://react.dev)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-blue.svg)](https://www.postgresql.org/)
[![Docker](https://img.shields.io/badge/Docker-Ready-2496ED.svg)](https://www.docker.com/)
[![Kubernetes](https://img.shields.io/badge/K8s-Ready-326CE5.svg)](https://kubernetes.io/)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

**A production-shaped distributed fintech system that lets UPI payments hop device-to-device through a Bluetooth/Wi-Fi-Direct mesh — with no internet — and settle automatically once any trusted bridge node reconnects.**

[Architecture](#-architecture) · [Quick Start](#-quick-start) · [Features](#-feature-highlights) · [Testing](#-testing) · [Demo Flow](#-demo-flow) · [API Docs](#-api-reference)

![Architecture Pipeline](docs/diagrams/architecture-pipeline.png)

</div>

---

## 📑 Table of Contents

- [Why This Project Exists](#-why-this-project-exists)
- [Feature Highlights](#-feature-highlights)
- [Architecture](#-architecture)
- [Quick Start](#-quick-start)
- [Testing](#-testing)
- [Demo Flow](#-demo-flow)
- [API Reference](#-api-reference)
- [Project Structure](#-project-structure)
- [Tech Stack](#-tech-stack)
- [Deployment](#-deployment)
- [License](#-license)

---

## 💡 Why This Project Exists

This is not a simple CRUD application. It is a portfolio-grade fintech simulation that demonstrates how to build an offline-capable UPI payment network with realistic production constraints:

- **Offline mesh routing** across simulated device neighbors
- **End-to-end hybrid cryptography** for packet confidentiality and authenticity
- **Idempotent settlement** when multiple bridges deliver the same packet
- **Fraud scoring, trust, and replay protection**
- **Durable retry and recovery** for transient failures
- **Live dashboard and observability** with Prometheus + Grafana

---

## ✨ Feature Highlights

### 🛰️ Offline Mesh Networking
- Multi-hop packet forwarding with TTL-based loop control
- Gossip-driven packet propagation between devices
- Bridge node upload after reconnecting to the internet
- Live mesh topology and packet volume visualization

### 🔒 Cryptographic Pipeline
- AES-256-GCM payload encryption
- RSA-2048 OAEP SHA-256 key wrapping
- Digital signatures over packet envelopes
- SHA-256 ciphertext hash for idempotency
- Freshness and replay protection built in

### 🔁 Settlement and Retry
- Atomic packet claim before expensive decryption
- `@Transactional` settlement across accounts
- Optimistic locking + unique packet hash guard
- Durable retry queue with exponential backoff and jitter
- Auto-failure classification: retry / permanent fail / duplicate

### 🛡️ Fraud and Trust
- Rule-based fraud scoring engine
- Velocity, amount anomaly, and suspicious path detection
- Device trust scoring and auto-blocking
- Audit log of fraud events and dashboard alerts

### 📊 Real-Time Dashboard
- React + Tailwind + Vite frontend
- Mesh graph using React Flow
- Live event log and analytics charts
- JWT-protected dashboard endpoints

---

## 🏗️ Architecture

![Architecture Pipeline](docs/diagrams/architecture-pipeline.png)

The system is divided into three main layers:

1. **Frontend**
   - React dashboard for payments, mesh control, and monitoring
   - Axios-based REST client plus WebSocket live stream
2. **Backend**
   - Spring Boot REST API for payment ingestion and mesh simulation
   - Core pipeline handles decryption, verification, fraud, and settlement
3. **Persistence & Observability**
   - PostgreSQL for ledger, devices, fraud, retry queue, and users
   - Redis-compatible cache for idempotency and scaling
   - Prometheus + Grafana for metrics and health

---

## 🚀 Quick Start

### Option A: Run with Docker Compose (recommended)

```powershell
cd deployment/docker
# Start the full stack. Docker Desktop must be running.
docker compose up --build
```

> If Docker asks for a JWT secret, you may set `JWT_SECRET` before running compose.

### Option B: Run locally

```bash
cd backend
./mvnw spring-boot:run
```

```bash
cd frontend
npm install
npm run dev
```

### Default URLs

| Service | URL |
|---|---|
| Frontend Dashboard | `http://localhost:3000` |
| Backend Swagger | `http://localhost:8080/swagger-ui.html` |
| Prometheus | `http://localhost:9090` |
| Grafana | `http://localhost:3001` |

---

## 🧪 Testing

### UI-based test flow

1. Open `http://localhost:3000`
2. Select a sender and receiver account
3. Enter an amount and PIN
4. Click **Inject into Mesh**
5. Click **Gossip Round** 2–3 times
6. Click **Flush Bridges**
7. Confirm the transaction appears in the dashboard

### API testing

Use Swagger at `http://localhost:8080/swagger-ui.html` for interactive exploration.

Important endpoints:
- `POST /api/v1/auth/register`
- `POST /api/v1/auth/login`
- `GET /api/v1/demo/server-key`
- `POST /api/v1/demo/send`
- `POST /api/v1/mesh/gossip`
- `POST /api/v1/mesh/flush`
- `GET /api/v1/dashboard/transactions`

### Run automated tests

```bash
cd backend
./mvnw test
```

Key tests:
- `IdempotencyConcurrencyTest` — packet settles exactly once across multiple bridges
- `CryptoServiceTest` — encryption/decryption roundtrip
- `RetryEngineBackoffTest` — retry timing and jitter

---

## 🎬 Demo Flow

This project simulates the full offline payment workflow:

1. **Compose payment**: create a packet with sender, receiver, amount, and TTL
2. **Mesh gossip**: simulate packet forwarding between devices
3. **Bridge flush**: upload from bridge node to backend
4. **Backend process**: validate, fraud-check, decrypt, and settle
5. **Dashboard update**: live confirmation in transaction and account views

---

## 📡 API Reference

The backend exposes these key API groups:

### Auth
- `POST /api/v1/auth/register`
- `POST /api/v1/auth/login`
- `POST /api/v1/auth/refresh`

### Demo
- `GET /api/v1/demo/server-key`
- `POST /api/v1/demo/send`

### Mesh
- `GET /api/v1/mesh/state`
- `POST /api/v1/mesh/gossip`
- `POST /api/v1/mesh/flush`
- `POST /api/v1/mesh/reset`
- `GET /api/v1/mesh/route/{sourceId}`

### Dashboard
- `GET /api/v1/dashboard/accounts`
- `GET /api/v1/dashboard/transactions`
- `GET /api/v1/dashboard/devices`
- `GET /api/v1/dashboard/fraud`
- `GET /api/v1/dashboard/retry`
- `GET /api/v1/dashboard/analytics`

### Bridge ingestion
- `POST /api/v1/bridge/ingest`

---

## 📁 Project Structure

```
upi-mesh-pro/
├── backend/
│   ├── src/main/java/com/upimesh/
│   │   ├── config/
│   │   ├── controller/
│   │   ├── dto/
│   │   ├── exception/
│   │   ├── model/
│   │   ├── repository/
│   │   ├── security/
│   │   └── service/
│   ├── src/main/resources/
│   └── pom.xml
├── frontend/
│   ├── src/
│   │   ├── components/
│   │   ├── hooks/
│   │   ├── services/
│   │   └── App.jsx
│   ├── package.json
│   └── vite.config.js
├── deployment/
│   ├── docker/
│   └── k8s/
└── docs/
```

---

## 🧰 Tech Stack

- **Backend**: Java 17, Spring Boot 3.3, Spring Security, Spring Data JPA, WebSocket
- **Frontend**: React 18, Vite, Tailwind CSS, React Flow, Recharts
- **Database**: PostgreSQL 16 (+ H2 for local development)
- **Cache**: Redis-compatible idempotency cache
- **Security**: JWT authentication, BCrypt passwords, RSA/AES hybrid crypto
- **Observability**: Spring Boot Actuator, Micrometer, Prometheus, Grafana
- **Deployment**: Docker Compose, Dockerfiles, Kubernetes manifests

---

## 🧾 Deployment

Run the full stack with Docker Compose:

```bash
cd deployment/docker
docker compose up --build
```

If you want to run frontend and backend separately, start the backend with Maven and the frontend with Vite.

---

## 📜 License

This project is licensed under the **MIT License**. See `LICENSE` for details.
'''

Path('README.md').write_text(readme_text, encoding='utf-8')
