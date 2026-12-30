# RentWear backend

REST API built with Java 21, Spring Boot 4.1, PostgreSQL 17, Flyway and JPA.

## Run locally

You need JDK 21 and Docker Desktop (running). You do not need to install Maven, because `mvnw` downloads it.

```bash
# In the root folder of the repo: start the database
docker compose up -d

cd backend
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
```

On macOS or Linux, run `chmod +x mvnw` once.

Open http://localhost:8080/api/health. The answer `{"status":"UP"}` means the backend works. Swagger UI is at
http://localhost:8080/swagger-ui.html.

In IntelliJ: choose **File → Open**, select the `backend` folder, then run `RentWearApplication`.

## Run the tests

```bash
./mvnw test                   # Windows: mvnw.cmd test
./mvnw verify                 # tests + coverage report in target/site/jacoco/index.html
```

The integration tests need Docker. They start their own PostgreSQL 17 container and run all Flyway migrations on it, so
they never touch your local database. Without Docker, `test` skips them, and `verify` fails because coverage drops below
the minimum.

## Local database

| | |
|---|---|
| Host | `localhost:5432` |
| Database | `rentwear` |
| User / password | `rentwear` / `rentwear` |

To start again with an empty database, run `docker compose down -v`, then `docker compose up -d`. This deletes all
local data.

## Configuration

The settings are in [application.yml](src/main/resources/application.yml). The default profile is `dev`
([application-dev.yml](src/main/resources/application-dev.yml)). A deployed server must set
`SPRING_PROFILES_ACTIVE=prod` and `JWT_SECRET` (at least 32 characters).

| Variable | Use |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | Database connection |
| `JWT_SECRET`, `JWT_EXPIRATION_MINUTES` | Token signing key and lifetime (default 1440 minutes) |
| `CORS_ALLOWED_ORIGINS` | Frontend addresses, separated by commas |
| `FRONTEND_URL` | Used in email links and after a VNPay payment |
| `PUBLIC_BASE_URL` | Public address of this backend, used for images and the VNPay return link |
| `CLIENT_IP_HEADER` | Header with the real client IP when the app is behind a proxy |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `ADMIN_FULL_NAME` | Create the first admin at startup if the email does not exist |

### Optional keys

The app runs without these keys. The feature is off until you add them.

| Feature | Variables | Without the keys |
|---|---|---|
| VNPay sandbox payment | `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET` | Creating a payment link returns 503. Customers can still pay on pickup. |
| Cloudinary upload | `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` | Upload returns 503. Staff can still paste a link. |
| Brevo email | `MAIL_API_KEY`, `MAIL_FROM` | No email is sent. In `dev`, the password reset link is written to the log. |

On your machine, put them in `backend/secrets.local.properties`, one `NAME=value` per line. Git ignores this file. Never
commit keys.

## Packages

All code is in `src/main/java/com/rentwear`. Each feature package has its controller, service, repository and `dto`
classes.

| Packages | Responsibility |
|---|---|
| `rental` | Availability, cart, orders, pickup, return, swap, extension |
| `payment`, `voucher`, `policy` | VNPay and payment records, discount codes, rental rules |
| `product`, `category`, `occasion`, `sizechart`, `media` | Catalogue, photos and videos |
| `inventory`, `timeline`, `maintenance` | Physical pieces, booking calendar, cleaning and repair |
| `auth`, `security`, `user`, `account` | Sign-in, access rules, profiles, account management |
| `customer`, `fitting`, `messaging`, `review`, `wishlist` | Customer records, fittings, chat, reviews, saved products |
| `mail`, `notification`, `job` | Email queue, notifications, background jobs |
| `dashboard`, `report`, `contract`, `audit` | Dashboards, Excel report, PDF contract, audit log |
| `store`, `health`, `common`, `config` | Store information, health check, shared code, settings |

## Migrations

File names are `V<number>__<description>.sql`, with two underscores. The files are in three folders:

| Folder | Content | Runs in |
|---|---|---|
| `db/migration` | Tables, and base data that every environment needs (rental rules, occasions, store) | All environments |
| `db/demo` | Demo catalogue: products, photos, sample counter orders, size charts, vouchers | All environments |
| `db/seed` | Sample accounts and test data | `dev` only |

- The three folders share one number sequence. The highest number now is **V26** (`V26__chat.sql`), so the next file is
  V27. Check all three folders before you add a file.
- Numbers 7, 8 and 22 are not used. Do not use them now, because Flyway expects new numbers to be higher.
- Do not change a file that is already on `main`. Add a new file instead.
- Hibernate uses `ddl-auto: validate`. The app does not start if an entity does not match its table.

## API rules

- Paths start with `/api`. JSON uses camelCase; the database uses snake_case.
- Money is a whole number of VND.
- For an error, throw `ApiException` in the service. The client receives `{ "code": "...", "message": "..." }`.

The full list of endpoints is in Swagger UI: http://localhost:8080/swagger-ui.html.
