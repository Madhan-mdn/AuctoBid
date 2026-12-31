# AuctoBid — Online Auction Marketplace

> **Discover. Bid. Own.**

AuctoBid is a full-stack, real-time online auction marketplace built with **React 19 + Vite** on the frontend, **Java 21 + Spring Boot 3.4.3** on the backend, and **MySQL** for persistent storage.

---

## Overview

AuctoBid enables sellers to list items with multi-image galleries and scheduled auction windows, while buyers browse, track watchlists, and place competitive bids in real time. Concurrency safety is enforced at the database level using MySQL pessimistic row locking (`SELECT ... FOR UPDATE`), and live bid updates and notifications are pushed over **STOMP WebSockets**.

---

## Main Features

- **Role-Based Access Control:** Separate workflows for **Buyers**, **Sellers**, and **Admins** secured with stateless **JWT (HS256)** authentication and **BCrypt** password hashing.
- **Auction Management:** Create, edit (with automatic pricing/schedule lock after the first bid), and cancel auctions; category analytics and related-lots recommendations.
- **Cloudinary Image Uploads:** Multi-image upload (up to 5 JPG/PNG/WebP images, max 5 MB each) with primary image ordering and automatic rollback cleanup on failure.
- **Concurrency-Safe Bidding Engine:** Pessimistic row-level locking (`LockModeType.PESSIMISTIC_WRITE`), minimum bid increment enforcement, and seller self-bid prevention.
- **Automated Auction Lifecycle:** 15-second background scheduler (`AuctionSchedulerService`) activates upcoming auctions and closes expired auctions with winner assignment.
- **Real-Time STOMP WebSockets:** Live bid updates, global activity feed, outbid alerts, auction-won/ended notifications, and admin dashboard events published strictly `AFTER_COMMIT`.
- **Watchlists & Notifications:** Save favorite auctions, track unread notification counts, and mark single or all notifications as read.
- **Admin Dashboard:** Platform statistics, user suspension/reactivation, and auction moderation.

---

## Technology Stack

| Layer | Technologies |
| :--- | :--- |
| **Frontend** | React 19, Vite 8, Tailwind CSS v4, Redux Toolkit, React Router v7, Axios, `@stomp/stompjs`, Motion, Lucide React |
| **Backend** | Java 21, Spring Boot 3.4.3, Spring Web, Spring Data JPA (Hibernate), Spring Security, `jjwt` (0.12.6), Bean Validation, Spring WebSocket (STOMP), Cloudinary SDK |
| **Database** | MySQL 8+ (`winbid_db`) with HikariCP connection pooling |
| **Build & Deploy** | Maven (`mvnw` / `mvnw.cmd`), npm, Docker (multi-stage Java 21), Railway, Vercel |

---

## Architecture Overview

```text
React 19 + Vite (Port 5173)
   │
   ├── REST (/api/**)  ──► Spring Security (JWT + Rate Limiters) ──► Controllers ──► Services ──► JPA / MySQL (winbid_db)
   │                                                                                    │
   └── STOMP (/ws)     ◄── SimpMessagingTemplate (AFTER_COMMIT) ◄── Domain Events ──────┘
                                                                                        │
                                                                                        └──► Cloudinary (Image Storage)
```

---

## Folder Structure

```text
AuctoBid/
├── client/                             # React + Vite frontend
│   ├── public/                         # Static assets (favicon.svg)
│   ├── src/
│   │   ├── components/                 # Reusable UI, home sections, motion primitives
│   │   ├── context/                    # ToastContext
│   │   ├── features/                   # Redux store & authSlice
│   │   ├── hooks/                      # Custom React hooks
│   │   ├── layouts/                    # MarketplaceLayout & SellerLayout
│   │   ├── pages/                      # Public, Buyer, Seller & Admin pages
│   │   ├── routes/                     # ProtectedRoute
│   │   ├── services/                   # Axios API clients & STOMP socket adapter
│   │   └── utils/                      # Currency, categories, UTC clock sync
│   ├── .env.example
│   ├── index.html
│   ├── package.json
│   ├── vercel.json
│   └── vite.config.js
│
├── server/                             # Java 21 Spring Boot backend
│   ├── .mvn/                           # Maven Wrapper files
│   ├── mvnw / mvnw.cmd                 # Maven Wrapper scripts
│   ├── pom.xml                         # Maven dependencies & Spring Boot 3.4.3
│   ├── Dockerfile                      # Multi-stage Java 21 production container
│   ├── railway.json                    # Railway deploy & /api/health config
│   ├── .env.example
│   └── src/
│       ├── main/
│       │   ├── java/com/auctobid/
│       │   │   ├── AuctoBidApplication.java
│       │   │   ├── config/             # CorsConfig, CloudinaryConfig
│       │   │   ├── controller/         # REST controllers (30 endpoints)
│       │   │   ├── dto/                # Request/Response records & ApiResponse
│       │   │   ├── entity/             # 6 JPA entities & enums
│       │   │   ├── event/              # Domain events (BidPlaced, AuctionCreated/Ended)
│       │   │   ├── exception/          # AppException & GlobalExceptionHandler
│       │   │   ├── repository/         # Spring Data JPA repositories
│       │   │   ├── security/           # JWT filter, SecurityConfig, RateLimitFilters
│       │   │   ├── service/            # Business logic & 15s AuctionSchedulerService
│       │   │   └── websocket/          # STOMP WebSocketConfig & AFTER_COMMIT listener
│       │   └── resources/
│       │       └── application.yml
│       └── test/java/com/auctobid/     # Integration & concurrency tests
│
├── .gitignore
└── README.md
```

---

## Prerequisites

- **Java JDK 21+** (`java -version`)
- **Maven 3.9+** (or use the included `server/mvnw` / `server/mvnw.cmd`)
- **MySQL Server 8+** (`winbid_db`)
- **Node.js 22+** and **npm**
- **Cloudinary** account (Cloud Name, API Key, API Secret)

---

## Local Installation & Environment Configuration

### 1. Clone the Repository
```powershell
git clone https://github.com/Madhan-mdn/AuctoBid.git
cd AuctoBid
```

### 2. Database Setup (`winbid_db`)
Ensure MySQL is running and the `winbid_db` database exists with its 6 tables (`users`, `auctions`, `auction_images`, `bids`, `watchlists`, `notifications`).

Spring Boot is configured with `spring.jpa.hibernate.ddl-auto: validate` in `server/src/main/resources/application.yml`, so it validates the schema on startup without modifying or deleting existing records.

### 3. Configure Backend Environment Variables
Set these environment variables in your PowerShell session before starting the backend (see `server/.env.example`):

```powershell
$env:DB_URL="jdbc:mysql://localhost:3306/winbid_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
$env:DB_USERNAME="root"
$env:DB_PASSWORD="YOUR_MYSQL_PASSWORD"
$env:JWT_SECRET="your-secret-at-least-32-characters-long"
$env:CLOUDINARY_CLOUD_NAME="your_cloud_name"
$env:CLOUDINARY_API_KEY="your_api_key"
$env:CLOUDINARY_API_SECRET="your_api_secret"
```

### 4. Start the Spring Boot Backend
```powershell
cd server
.\mvnw.cmd spring-boot:run
```
- Runs on `http://localhost:5000`
- Health check: `http://localhost:5000/api/health`

### 5. Start the React Frontend
Open a second terminal:
```powershell
cd client
npm install
npm run dev
```
- Runs on `http://localhost:5173`
- Vite proxies `/api` and `/ws` to `http://localhost:5000`.

---

## API & WebSocket Endpoints

### REST API (`/api`)
- **Health:** `GET /api/health`
- **Auth:** `POST /api/auth/register`, `POST /api/auth/login`, `GET /api/auth/me`, `PATCH /api/auth/me`, `PATCH /api/auth/password`
- **Auctions:** `GET /api/auctions`, `GET /api/auctions/categories`, `GET /api/auctions/my`, `GET /api/auctions/{id}`, `GET /api/auctions/{id}/related`, `POST /api/auctions`, `PATCH /api/auctions/{id}`, `DELETE /api/auctions/{id}`
- **Bids:** `POST /api/bids`, `GET /api/bids/recent`, `GET /api/bids/my`, `GET /api/bids/seller`, `GET /api/bids/auction/{auctionId}`
- **Watchlists:** `GET /api/watchlists`, `POST /api/watchlists/{auctionId}`, `DELETE /api/watchlists/{auctionId}`
- **Notifications:** `GET /api/notifications`, `PATCH /api/notifications/read-all`, `PATCH /api/notifications/{id}/read`
- **Admin:** `GET /api/admin/stats`, `GET /api/admin/users`, `PATCH /api/admin/users/{id}/status`, `GET /api/admin/auctions`, `DELETE /api/admin/auctions/{id}`

### STOMP WebSocket (`/ws`)
- **Public Auction Room:** `/topic/auctions/{auctionId}` (`bid:new`, `auction:ended`)
- **Global Live Activity:** `/topic/activity`
- **Private User Notifications:** `/user/queue/notifications` (JWT required on STOMP `CONNECT`)
- **Admin Feed:** `/topic/admins` (`ROLE_ADMIN` required)

---

## Production Build

### Backend
```powershell
cd server
.\mvnw.cmd clean package
```
Generates `server/target/auctobid-api-1.0.0.jar`.

### Frontend
```powershell
cd client
npm install
npm run build
```
Generates production static assets in `client/dist/`.

---

## Deployment Preparation

For full step-by-step instructions (including dual deployment alongside an existing WinBid instance, `auctobid_db` SQL initialization, Railway, and Vercel), see [docs/deployment/DEPLOYMENT_GUIDE.md](docs/deployment/DEPLOYMENT_GUIDE.md).

- **Backend (Railway / Docker):** Uses `server/Dockerfile` (multi-stage Maven + Eclipse Temurin 21 JRE) and `server/railway.json` (`/api/health` healthcheck). Set `SPRING_PROFILES_ACTIVE=production`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET` (required, 32+ chars), `CLIENT_URL` (your Vercel URL), and `CLOUDINARY_*`.
- **Frontend (Vercel):** Uses `client/vercel.json` SPA rewrite. Set `VITE_API_URL=https://<your-backend-domain>/api`.
- **Database:** Managed MySQL 8+ with `auctobid_db` initialized via `docs/deployment/database-setup.sql` and `ddl-auto=validate`.

---

## Screenshots

### Homepage & Live Marketplace
Discover featured lots, real-time activity, and active auctions.

![AuctoBid Homepage](docs/screenshots/homepage.png)

### Browse Auctions
Filter and sort active auctions with live pricing, product imagery, and countdown timers.

![AuctoBid Marketplace](docs/screenshots/marketplace.png)

### Auction Details & Bidding
Inspect high-resolution product galleries, bid history, and place real-time bids.

![AuctoBid Auction Details](docs/screenshots/auction-details.png)

### Seller Dashboard & Create Auction
Track listing statistics, live auction status, and publish new lots with multi-image Cloudinary uploads.

![AuctoBid Seller Dashboard](docs/screenshots/seller-dashboard.png)

![AuctoBid Create Auction](docs/screenshots/create-auction.png)

### Buyer Watchlist
Monitor saved lots, current highest bids, and auction status from the buyer dashboard.

![AuctoBid Buyer Watchlist](docs/screenshots/buyer-watchlist.png)

### Authentication & Mobile Responsive View
JWT-secured login and responsive mobile layout (`390 × 844`).

| Login | Mobile Homepage |
| :---: | :---: |
| ![AuctoBid Login](docs/screenshots/login.png) | ![AuctoBid Mobile Homepage](docs/screenshots/mobile-homepage.png) |
