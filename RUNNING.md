# Run RentWear Locally

Prerequisites: Docker Desktop, Node.js, and Java.

From the repository root, run:

```powershell
npm run dev:full
```

This starts PostgreSQL with Docker Compose, then starts the Spring Boot backend and Vite frontend. You do not need to run `docker compose up -d` separately. Keep this terminal open while using the app; press `Ctrl+C` here to stop the services.

Run only one development instance. If ports are already occupied, stop the older RentWear server with `Ctrl+C` before starting again. The expected local addresses are `http://localhost:5173` for the frontend and `http://localhost:8080/api/health` for the backend health check.
