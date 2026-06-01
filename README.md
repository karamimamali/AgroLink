# AgroLink Fullstack Hackathon App

A fullstack marketplace connecting farmers and restaurants.

## Tech Stack
- Backend: Java 21, Spring Boot 3, Spring Web, Spring Data JPA, Validation, H2
- Frontend: React + Vite

## What Is Implemented
- Farmer registration with VOEN, identity/contact data, farm location, soil info, certificates
- Restaurant registration with business/contact/location data
- Login for both roles
- Product listing support for:
  - Available now
  - Upcoming harvest (with expected harvest date)
- Product details including farmer profile and rating
- Restaurant pricing model:
  - Final price shown as farmer price + 15% commission
  - Optional partner logistics price: farmer + logistics + 15% commission
- Cart and order placement flow
- Payment action that triggers farmer notification (in-app + SMS stub)
- Farmer marks orders ready, triggers logistics partner notification stub when relevant
- WhatsApp chatbot simulation endpoint that creates listings from a text message
- Seed demo data for fast demo

## Project Structure
- `backend/` Spring Boot API
- `frontend/` React client

## Run Locally

### 1) Start backend
```bash
cd backend
mvn spring-boot:run
```
Backend runs on `http://localhost:8080`.

### 2) Start frontend
```bash
cd frontend
npm install
npm run dev
```
Frontend runs on `http://localhost:5173`.

## Demo Accounts (seeded)
- Farmer: `farmer@agrolink.io` / `demo123`
- Restaurant: `restaurant@agrolink.io` / `demo123`

## Main API Endpoints
- `POST /api/auth/register/farmer`
- `POST /api/auth/register/restaurant`
- `POST /api/auth/login`
- `GET /api/products`
- `GET /api/products/{id}`
- `POST /api/products` (farmer, `X-Auth-Token`)
- `POST /api/orders/preview`
- `POST /api/orders` (restaurant)
- `POST /api/orders/{orderId}/pay` (restaurant)
- `POST /api/orders/{orderId}/ready` (farmer)
- `GET /api/orders/my` (restaurant)
- `GET /api/orders/farmer` (farmer)
- `GET /api/notifications/my`
- `POST /api/chatbot/whatsapp/simulate` (farmer)

## Notes
- Authentication is token-based for hackathon speed and uses `X-Auth-Token` header.
- SMS and logistics integration are implemented as stubs and stored as notifications.
- Styling palette and UI direction are aligned to the uploaded logo colors.
