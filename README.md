# RentWear

Web application for renting clothes. Group Project at USTH (University of Science and Technology of Hanoi).

**Live site:** https://wear-rental.vercel.app (the first load can take 1–2 minutes, because the free server sleeps)

| Home page | Product page |
|---|---|
| ![Home page](docs/images/home.webp) | ![Product page](docs/images/product-detail.webp) |
| **Customer: order detail** | **Staff: order detail** |
| ![Customer order detail](docs/images/my-rental.webp) | ![Staff order detail](docs/images/staff-order.webp) |
| **Staff: booking calendar** | **Admin: dashboard** |
| ![Staff booking calendar](docs/images/staff-timeline.webp) | ![Admin dashboard](docs/images/admin-dashboard.webp) |

## Features

- **Customer:** search products and see free days, order with a cart and vouchers, pay with VNPay (sandbox, no real
  money) or on pickup, cancel or extend a rental, download the contract, book a fitting, write reviews, save a wishlist,
  chat with the store.
- **Staff:** confirm payments, hand over and take back clothes with late or damage fees, create counter orders, manage
  products, stock, cleaning and repair, view customers, manage fittings, answer chat.
- **Admin:** everything staff can do, plus dashboard, Excel report, accounts, categories, vouchers, reviews, rental
  rules, audit log and background jobs. Refunds are paid by hand and recorded here, not sent through VNPay.

## Architecture

```mermaid
flowchart LR
    B[Browser]
    V["Vercel<br/>React app"]
    R["Render<br/>Spring Boot API"]
    N[("Neon<br/>PostgreSQL")]
    P["VNPay sandbox"]
    C["Cloudinary<br/>photos and videos"]
    M["Brevo<br/>email"]
    B -->|loads the web app| V
    B -->|REST API with JWT| R
    B -->|pays on the VNPay page| P
    B -->|staff upload files| C
    P -->|payment result, IPN| R
    R -->|SQL| N
    R -->|sends email| M
```

- **Frontend:** React 18, React Router 6, Vite 5
- **Backend:** Java 21, Spring Boot 4.1, Spring Security, JPA, Flyway
- **Database:** PostgreSQL 17

## Run locally

You need Docker Desktop (running), Node.js 20 or newer, and JDK 21. Ports 5432, 8080 and 5173 must be free.

```bash
git clone https://github.com/HuaThaiDuong/wear-rental.git
cd wear-rental
chmod +x backend/mvnw    # macOS and Linux only
npm run dev:full
```

This starts the database, the backend and the frontend. Open http://localhost:5173. Press `Ctrl+C` to stop, then run
`docker compose down` to stop the database.

API: see Swagger at http://localhost:8080/swagger-ui.html when the app runs locally.

Sample accounts, on your machine only:

| Role | Email | Password |
|---|---|---|
| Customer | `customer@rentwear.test` | `Customer@123` |
| Staff | `staff@rentwear.test` | `Staff@123` |
| Admin | `admin@rentwear.test` | `Admin@123` |

VNPay, file upload and email need [optional keys](backend/README.md#optional-keys). The rest works without them.

## Run the tests

```bash
cd backend
./mvnw test          # Windows: mvnw.cmd test
./mvnw verify        # tests + coverage report in target/site/jacoco/index.html, needs Docker
```

The integration tests start their own PostgreSQL 17 in Docker (Testcontainers) and never touch the development
database. Without Docker, `test` skips them, and `verify` fails because coverage drops below the minimum.
The frontend has no automated tests.

## Documentation

- [Architecture](docs/architecture.md): order states, double booking, payment
- [Database](docs/database.md): diagrams and tables
- [Backend](backend/README.md): configuration, packages, migrations
- [Frontend](frontend/README.md): folders and routes

## Team

Hua Thai Duong (Leader), Nguyen Ngoc Minh Hieu, Nguyen Cao Viet Anh, Nguyen Tien Dat, Vuong Minh Tuan, Nguyen The Anh,
Duong Duc Thinh
