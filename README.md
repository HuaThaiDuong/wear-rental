# wear-rental
Clothing Rental Management Web Application Group Project

## Cấu trúc

- `frontend/` – React 18 + Vite (xem `frontend/README.md`)
- `backend/` – Spring Boot REST API (xem `backend/README.md`)
- `docker-compose.yml` – PostgreSQL cho môi trường dev
- `scripts/dev-full.mjs` – bật cả database, backend và frontend bằng một lệnh

## Chạy nhanh

Cần có: Docker Desktop, Node.js, JDK 21. Lần đầu cài thư viện frontend: `cd frontend && npm install`.

Ở thư mục gốc:

```bash
npm run dev:full
```

Lệnh này chạy `docker compose up -d` (PostgreSQL), rồi bật backend (`mvnw spring-boot:run`) và frontend (`npm run dev`). `Ctrl+C` để tắt cả hai. Chi tiết xem `RUNNING.md`.

- Frontend: http://localhost:5173
- Backend: http://localhost:8080 (kiểm tra: http://localhost:8080/api/health)

Chạy riêng từng phần:

```bash
docker compose up -d                 # bật database
cd backend && ./mvnw spring-boot:run # bật backend ở http://localhost:8080
cd frontend && npm run dev           # bật frontend ở http://localhost:5173
```

## Ghi chú

- Flyway chạy migration (`backend/src/main/resources/db/migration`, profile dev chạy thêm `db/seed`) khi backend khởi động, không chạy khi `./mvnw test`.
