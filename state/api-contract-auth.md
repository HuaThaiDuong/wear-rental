# API Contract: Tài khoản & phân quyền (Iter1, v1, 07/12/2026)

*Ưu tiên 1 của Iter1. Viết theo repo `main` (commit `cd7e3d6`). Frontend và backend đều làm theo file này; ai lệch so với contract thì người đó sửa. Các chỗ Claude tự quyết thay nhóm nằm ở mục 10 "Đã chốt" (Dương duyệt ngày 07/12/2026).*

## 0. Quy ước chung (giữ nguyên contract Home)
- Mọi API bắt đầu bằng `/api`. Backend cổng 8080, frontend (Vite) cổng 5173
- JSON camelCase, database snake_case
- Lỗi luôn có dạng `{ "code": "...", "message": "..." }`. Backend ném `ApiException(HttpStatus, code, message)`; lỗi `@Valid` tự thành `VALIDATION_ERROR` qua `GlobalExceptionHandler` có sẵn
- `message` viết tiếng Việt, frontend hiển thị nguyên văn. Frontend tự kiểm tra form trước khi gửi (cùng quy tắc mục 4), nên `VALIDATION_ERROR` từ backend chỉ là lớp chặn thứ hai
- Thời gian trả về dạng ISO-8601 UTC: `"2026-12-07T06:30:00Z"`
- Trả `204 No Content` thì không có body

## 1. Token
| Mục | Quy ước |
|---|---|
| Loại | JWT ký HS256, chỉ có access token (không có refresh token) |
| Gửi lên | Header `Authorization: Bearer <token>` cho mọi API cần đăng nhập |
| Thời hạn | 24 giờ (`app.jwt.expiration-minutes: 1440`). Hết hạn thì đăng nhập lại |
| Nội dung token | `sub` = id user (chuỗi, vd `"3"`), `role` = `CUSTOMER`/`STAFF`/`ADMIN`, `email`, `iss` = `rentwear`, `iat`, `exp` |
| Khóa ký | `app.jwt.secret`, tối thiểu 32 ký tự. Dev: giá trị mặc định trong `application-dev.yml`. Prod: biến môi trường `JWT_SECRET`, không có mặc định (thiếu thì app không chạy) |
| Frontend lưu | `localStorage`, key `rentwear_token`. **Chỉ lưu token**; thông tin user lấy lại bằng `GET /api/me` mỗi lần mở web |
| Đăng xuất | Không có API. Frontend xóa token và user khỏi bộ nhớ |

**Backend trả gì khi không qua được:**

| Trường hợp | HTTP | `code` | Frontend xử lý |
|---|---|---|---|
| Không gửi token, token sai chữ ký/hỏng, token hết hạn, user trong token không còn | 401 | `UNAUTHORIZED` | Nếu request **có gửi token**: xóa token, chuyển tới `/login?redirect=<trang hiện tại>&reason=expired`, trang login hiện "Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại" |
| Token đúng nhưng sai role | 403 | `FORBIDDEN` | **Không** đăng xuất. Hiện trang "Bạn không có quyền truy cập trang này" |

- 401/403 ở tầng Security phải trả JSON đúng dạng lỗi chung (tự viết `AuthenticationEntryPoint` và `AccessDeniedHandler`). `GlobalExceptionHandler` không bắt được lỗi ở filter
- Bắt 401 chỉ khi request có gửi token. Login sai mật khẩu cũng là 401 (`INVALID_CREDENTIALS`) nhưng không gửi token, nên chỉ hiện lỗi trên form
- Không có API nào trả 401 cho lỗi nghiệp vụ khi đã đăng nhập (vd sai mật khẩu hiện tại là **400**), để frontend không đăng xuất nhầm
- CORS: token đi bằng header, không dùng cookie, nên `CorsConfig` hiện tại dùng được luôn (`allowedHeaders("*")` đã cho phép `Authorization`). Security phải bật `cors()` để preflight `OPTIONS` không bị 401

## 2. Phân quyền đường dẫn (backend)
Xét từ trên xuống, dòng đầu tiên khớp thì áp dụng:

| Đường dẫn | Ai được gọi |
|---|---|
| `OPTIONS /**` | Public (preflight CORS) |
| `POST /api/auth/register`, `/api/auth/login`, `/api/auth/forgot-password`, `/api/auth/reset-password` | Public |
| `GET /api/categories/**`, `GET /api/products/**` | **Public, giữ như Home.** Bao gồm `GET /api/products?sort=popular` đang có trên main và `GET /api/products/featured` theo contract Home |
| `GET /api/stores/**`, `GET /api/health` | Public |
| `GET /images/**` (ảnh trong `static/`), `/error` | Public. Quên dòng này thì ảnh sản phẩm bị 401, còn lỗi 404/500 bị biến thành 401 |
| `/api/me`, `/api/me/**` | Đã đăng nhập, mọi role |
| `/api/staff/**` | `STAFF`, `ADMIN` |
| `/api/admin/**` | `ADMIN` |
| Mọi đường dẫn còn lại | Đã đăng nhập (mặc định chặn) |

- Chỉ **GET** danh mục/sản phẩm là public. API thêm/sửa/xóa (Iter3) đặt dưới `/api/staff/...` hoặc `/api/admin/...` (vd `POST /api/staff/products`), không đặt `POST /api/products`
- ADMIN có mọi quyền của STAFF: `/api/staff/**` cho cả hai role

**Route frontend** (chặn ở frontend chỉ để hiển thị, backend mới là chỗ chặn thật):

| Route | Ai vào được | Ghi chú |
|---|---|---|
| `/login`, `/register`, `/forgot-password` | Chưa đăng nhập | Đã đăng nhập thì chuyển về `/` |
| `/reset-password?token=...` | Ai cũng vào được | |
| `/account/profile`, `/account/password` | Đã đăng nhập | Chưa đăng nhập → `/login?redirect=...` |
| `/staff/*` | STAFF, ADMIN | Layout dashboard. Sai role → trang 403 |
| `/admin/*` | ADMIN | Layout dashboard. Sai role → trang 403 |

Sau khi đăng nhập: có `redirect` thì quay về đó; không có thì CUSTOMER → `/`, STAFF → `/staff`, ADMIN → `/admin`.

## 3. Các API

### Object dùng chung
**`UserResponse`** (trả về ở login, register, `GET/PUT /api/me`):
```json
{
  "id": 3,
  "email": "customer@rentwear.test",
  "fullName": "Nguyễn Minh Anh",
  "phone": "0912345678",
  "address": "12 Hoàng Quốc Việt, Cầu Giấy, Hà Nội",
  "role": "CUSTOMER",
  "measurements": {
    "heightCm": 160,
    "weightKg": 50,
    "bustCm": 84,
    "waistCm": 66,
    "hipCm": 90
  },
  "createdAt": "2026-12-07T06:30:00Z"
}
```
- `measurements` luôn là object, không bao giờ `null`; từng field bên trong có thể `null` (chưa nhập)
- `address` có thể `null`. Không trả `passwordHash`, `status`

**`AuthResponse`** (trả về ở login, register):
```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9...",
  "tokenType": "Bearer",
  "expiresIn": 86400,
  "user": { "...": "UserResponse" }
}
```
`expiresIn` tính bằng giây.

### 3.1 Đăng ký
```
POST /api/auth/register        (public)
```
```json
{ "fullName": "Nguyễn Minh Anh", "email": "minhanh@gmail.com", "phone": "0912345678", "password": "matkhau123" }
```
- **201** + `AuthResponse` (đăng ký xong là đăng nhập luôn)
- `role` luôn là `CUSTOMER`. Body có gửi `role` thì backend bỏ qua
- Email được trim + chuyển chữ thường trước khi kiểm tra trùng và lưu
- Lỗi: `VALIDATION_ERROR` 400, `EMAIL_EXISTS` 409

### 3.2 Đăng nhập
```
POST /api/auth/login           (public)
```
```json
{ "email": "customer@rentwear.test", "password": "Customer@123" }
```
- **200** + `AuthResponse`
- Thứ tự kiểm tra: tìm email (trim + chữ thường) → so mật khẩu → đúng rồi mới xét `status`. Sai email hay sai mật khẩu đều trả cùng một lỗi, để không lộ email nào đã đăng ký
- Lỗi: `VALIDATION_ERROR` 400 (bỏ trống), `INVALID_CREDENTIALS` 401, `ACCOUNT_LOCKED` 403

### 3.3 Xem hồ sơ
```
GET /api/me                    (đã đăng nhập)
```
- **200** + `UserResponse`, đọc từ database (không đọc từ token)
- Lỗi: `UNAUTHORIZED` 401

### 3.4 Sửa hồ sơ + số đo
```
PUT /api/me                    (đã đăng nhập)
```
```json
{
  "fullName": "Nguyễn Minh Anh",
  "phone": "0912345678",
  "address": "12 Hoàng Quốc Việt, Cầu Giấy, Hà Nội",
  "measurements": { "heightCm": 160, "weightKg": 50, "bustCm": 84, "waistCm": 66, "hipCm": null }
}
```
- **200** + `UserResponse` sau khi lưu; backend cập nhật `updated_at`
- PUT = gửi đủ cả form: `address` hoặc số đo nào thiếu/`null` thì lưu `null`. `fullName`, `phone` bắt buộc. Thiếu cả object `measurements` thì coi như 5 số đo đều `null`
- Không đổi được `email`, `role` ở API này; gửi lên thì bỏ qua
- Lỗi: `VALIDATION_ERROR` 400, `UNAUTHORIZED` 401

### 3.5 Đổi mật khẩu
```
PUT /api/me/password           (đã đăng nhập)
```
```json
{ "currentPassword": "Customer@123", "newPassword": "matkhaumoi456" }
```
- **204**. Token đang dùng vẫn còn hiệu lực, không bắt đăng nhập lại
- Ô "Nhập lại mật khẩu mới" chỉ kiểm ở frontend, không gửi lên
- Lỗi: `VALIDATION_ERROR` 400, `WRONG_PASSWORD` 400, `SAME_PASSWORD` 400, `UNAUTHORIZED` 401

### 3.6 Quên mật khẩu
```
POST /api/auth/forgot-password (public)
```
```json
{ "email": "customer@rentwear.test" }
```
- **Luôn 204**, kể cả khi email không tồn tại hoặc tài khoản bị khóa (không lộ email nào đã đăng ký). Chỉ trả `VALIDATION_ERROR` khi email sai định dạng
- Backend (chỉ khi email tồn tại và `ACTIVE`):
  1. Đánh dấu mọi token reset chưa dùng của user này là đã dùng (`used_at = now()`)
  2. Sinh token: 32 byte `SecureRandom` → Base64 URL-safe, bỏ dấu `=` (43 ký tự)
  3. Lưu **SHA-256 (hex)** của token vào `password_reset_tokens`, `expires_at = now() + 30 phút`
  4. Chưa có email: ghi log mức INFO
     `[DEV] Link đặt lại mật khẩu cho customer@rentwear.test (hết hạn 14:05): http://localhost:5173/reset-password?token=<token>`
     Phần đầu link lấy từ `app.frontend-url` (mặc định `http://localhost:5173`)
- Frontend hiện: "Nếu email đã đăng ký, link đặt lại mật khẩu đã được gửi." (dev: mở log backend để lấy link)

### 3.7 Đặt lại mật khẩu
```
POST /api/auth/reset-password  (public)
```
```json
{ "token": "q3Zx...43 ký tự", "newPassword": "matkhaumoi456" }
```
- **204**. Backend băm token → tìm dòng có `used_at IS NULL` và `expires_at > now()` → đổi `password_hash`, đặt `used_at = now()`
- Không tự đăng nhập. Frontend chuyển tới `/login` và hiện "Đặt lại mật khẩu thành công, vui lòng đăng nhập"
- Lỗi: `VALIDATION_ERROR` 400, `INVALID_RESET_TOKEN` 400 (không có, đã dùng hoặc hết hạn đều trả lỗi này)

### 3.8 API thử phân quyền (tạm thời)
```
GET /api/staff/ping   (STAFF, ADMIN)  → 200 { "status": "OK" }
GET /api/admin/ping   (ADMIN)         → 200 { "status": "OK" }
```
Dương làm để test luật ở mục 2 trước khi có API staff/admin thật. Xóa khi Iter3 có API thật.

## 4. Ràng buộc dữ liệu
Frontend và backend dùng cùng quy tắc. Backend dùng annotation của Bean Validation, `message` tiếng Việt.

| Field | Bắt buộc | Quy tắc | Message gợi ý |
|---|---|---|---|
| `email` | Có | Trim, ≤ 255 ký tự, đúng định dạng email (có `@`, tên miền có dấu chấm). Backend chuyển chữ thường | "Email không hợp lệ" |
| `password`, `newPassword` | Có | 8–64 ký tự, có ít nhất 1 chữ cái và 1 chữ số, **không dấu, không khoảng trắng**. Regex: `^(?=.*[A-Za-z])(?=.*\d)[\x21-\x7E]{8,64}$`. Không trim | "Mật khẩu 8–64 ký tự, gồm chữ và số, không dấu, không khoảng trắng" |
| `currentPassword` (login: `password`) | Có | Không rỗng (không áp quy tắc độ mạnh) | "Vui lòng nhập mật khẩu" |
| `fullName` | Có | Trim, 2–100 ký tự | "Họ tên từ 2 đến 100 ký tự" |
| `phone` | Có | Số di động VN 10 số: `^0[35789]\d{8}$`. Frontend bỏ khoảng trắng và dấu chấm trước khi gửi | "Số điện thoại không hợp lệ (10 số, bắt đầu bằng 03/05/07/08/09)" |
| `address` | Không | ≤ 255 ký tự | "Địa chỉ tối đa 255 ký tự" |
| `measurements.heightCm` | Không | Số nguyên 100–220 (cm) | "Chiều cao từ 100 đến 220 cm" |
| `measurements.weightKg` | Không | Số nguyên 30–200 (kg) | "Cân nặng từ 30 đến 200 kg" |
| `measurements.bustCm` | Không | Số nguyên 50–160 (cm) | "Vòng ngực từ 50 đến 160 cm" |
| `measurements.waistCm` | Không | Số nguyên 40–150 (cm) | "Vòng eo từ 40 đến 150 cm" |
| `measurements.hipCm` | Không | Số nguyên 50–170 (cm) | "Vòng hông từ 50 đến 170 cm" |
| `token` (reset) | Có | Không rỗng, ≤ 100 ký tự | "Link không hợp lệ" |

Ô số đo trên frontend dùng `<input type="number" step="1">`, để trống thì gửi `null`.

## 5. Bảng mã lỗi

| `code` | HTTP | Khi nào | `message` gợi ý |
|---|---|---|---|
| `VALIDATION_ERROR` | 400 | Body sai ràng buộc mục 4 (đã có sẵn trong handler) | `"phone: Số điện thoại không hợp lệ; ..."` |
| `BAD_REQUEST` | 400 | JSON hỏng, sai kiểu (đã có sẵn) | "Dữ liệu gửi lên không hợp lệ" |
| `EMAIL_EXISTS` | 409 | Đăng ký email đã có (không phân biệt hoa thường) | "Email này đã được đăng ký" |
| `INVALID_CREDENTIALS` | 401 | Login sai email hoặc mật khẩu | "Email hoặc mật khẩu không đúng" |
| `ACCOUNT_LOCKED` | 403 | Login đúng mật khẩu nhưng `status = 'LOCKED'` | "Tài khoản đã bị khóa, vui lòng liên hệ cửa hàng" |
| `UNAUTHORIZED` | 401 | Thiếu token, token hỏng/hết hạn, user không còn | "Vui lòng đăng nhập" / "Phiên đăng nhập đã hết hạn" |
| `FORBIDDEN` | 403 | Có token nhưng sai role | "Bạn không có quyền thực hiện thao tác này" |
| `WRONG_PASSWORD` | 400 | Đổi mật khẩu: mật khẩu hiện tại sai | "Mật khẩu hiện tại không đúng" |
| `SAME_PASSWORD` | 400 | Mật khẩu mới trùng mật khẩu hiện tại | "Mật khẩu mới phải khác mật khẩu hiện tại" |
| `INVALID_RESET_TOKEN` | 400 | Token reset không có, đã dùng hoặc hết hạn | "Link đặt lại mật khẩu không hợp lệ hoặc đã hết hạn" |
| `INTERNAL_ERROR` | 500 | Lỗi khác (đã có sẵn) | "Lỗi hệ thống, vui lòng thử lại sau" |

## 6. Database: `V5__create_users.sql`

File `backend/src/main/resources/db/migration/V5__create_users.sql`. Đã chạy thử trên PostgreSQL sau V1–V4.

```sql
-- =============================================================
-- V5: Tài khoản & phân quyền (users) + token đặt lại mật khẩu
-- KHÔNG sửa file này sau khi đã merge vào main. Cần đổi thì tạo file mới với số tiếp theo.
-- =============================================================

-- Tài khoản: khách hàng, nhân viên, quản trị viên
CREATE TABLE users (
    id             BIGSERIAL     PRIMARY KEY,
    email          VARCHAR(255)  NOT NULL UNIQUE
                   CHECK (email = lower(email)),            -- luôn lưu chữ thường
    password_hash  VARCHAR(100)  NOT NULL,                  -- BCrypt, 60 ký tự
    full_name      VARCHAR(100)  NOT NULL,
    phone          VARCHAR(20),                             -- API đăng ký bắt buộc; NULL cho tài khoản tạo tay
    address        VARCHAR(255),
    role           VARCHAR(20)   NOT NULL DEFAULT 'CUSTOMER'
                   CHECK (role IN ('CUSTOMER', 'STAFF', 'ADMIN')),
    status         VARCHAR(20)   NOT NULL DEFAULT 'ACTIVE'
                   CHECK (status IN ('ACTIVE', 'LOCKED')),  -- LOCKED: không đăng nhập được
    -- Số đo cơ thể (gợi ý size). NULL = chưa nhập
    height_cm      INT  CHECK (height_cm BETWEEN 100 AND 220),
    weight_kg      INT  CHECK (weight_kg BETWEEN 30 AND 200),
    bust_cm        INT  CHECK (bust_cm   BETWEEN 50 AND 160),   -- vòng ngực
    waist_cm       INT  CHECK (waist_cm  BETWEEN 40 AND 150),   -- vòng eo
    hip_cm         INT  CHECK (hip_cm    BETWEEN 50 AND 170),   -- vòng hông
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_users_role ON users(role);

-- Token đặt lại mật khẩu (quên mật khẩu). Chỉ lưu SHA-256 của token, không lưu token gốc
CREATE TABLE password_reset_tokens (
    id          BIGSERIAL    PRIMARY KEY,
    user_id     BIGINT       NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash  VARCHAR(64)  NOT NULL UNIQUE,               -- SHA-256 dạng hex
    expires_at  TIMESTAMPTZ  NOT NULL,                      -- tạo lúc + 30 phút
    used_at     TIMESTAMPTZ,                                -- NULL = chưa dùng
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_password_reset_tokens_user ON password_reset_tokens(user_id);
```

**Map sang Entity** (theo bảng map của contract Home): `INT` → `Integer`, `role`/`status` → enum `Role`, `UserStatus` + `@Enumerated(EnumType.STRING)`, `TIMESTAMPTZ` → `Instant`. Năm số đo là 5 cột phẳng trong Entity; DTO gom lại thành object `measurements`. `token_hash` để `VARCHAR`, không dùng `CHAR`, vì `ddl-auto: validate` sẽ báo lệch kiểu.

**Lưu ý số version Flyway:** `db/migration` và `db/seed` dùng chung một dãy số. Seed tài khoản lấy V6, nên **migration cấu trúc tiếp theo phải là V7**. Trước khi đặt số, xem cả hai thư mục.

## 7. Tài khoản seed (chỉ dev): `db/seed/V6__seed_users.sql`

Băm mật khẩu ngay trong Postgres bằng `pgcrypto` (có sẵn trong image `postgres:17-alpine`), không phải dán hash tay. Spring `BCryptPasswordEncoder` đọc được hash `$2a$` này (đã kiểm tra hash đúng mật khẩu).

```sql
-- =============================================================
-- V6 (seed, chỉ chạy ở profile dev): tài khoản mẫu để cả nhóm test
-- Mật khẩu được băm BCrypt ngay trong Postgres bằng pgcrypto (Spring đọc được dạng $2a$).
-- KHÔNG sửa file này sau khi đã chạy.
-- =============================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

INSERT INTO users (email, password_hash, full_name, phone, address, role,
                   height_cm, weight_kg, bust_cm, waist_cm, hip_cm) VALUES
    ('admin@rentwear.test',    crypt('Admin@123',    gen_salt('bf', 10)), 'Quản trị RentWear',  '0901000001', NULL, 'ADMIN',    NULL, NULL, NULL, NULL, NULL),
    ('staff@rentwear.test',    crypt('Staff@123',    gen_salt('bf', 10)), 'Nhân viên Cửa hàng', '0901000002', NULL, 'STAFF',    NULL, NULL, NULL, NULL, NULL),
    ('customer@rentwear.test', crypt('Customer@123', gen_salt('bf', 10)), 'Nguyễn Minh Anh',    '0912345678', '12 Hoàng Quốc Việt, Cầu Giấy, Hà Nội', 'CUSTOMER', 160, 50, 84, 66, 90),
    ('customer2@rentwear.test',crypt('Customer@123', gen_salt('bf', 10)), 'Trần Quốc Bảo',      '0987654321', NULL, 'CUSTOMER', NULL, NULL, NULL, NULL, NULL);

INSERT INTO users (email, password_hash, full_name, phone, role, status) VALUES
    ('locked@rentwear.test',   crypt('Customer@123', gen_salt('bf', 10)), 'Tài khoản Bị khóa',  '0901000009', 'CUSTOMER', 'LOCKED');
```

| Email | Mật khẩu | Role | Dùng để thử |
|---|---|---|---|
| `admin@rentwear.test` | `Admin@123` | ADMIN | `/admin`, `/staff` |
| `staff@rentwear.test` | `Staff@123` | STAFF | `/staff`; vào `/admin` phải ra 403 |
| `customer@rentwear.test` | `Customer@123` | CUSTOMER | Hồ sơ đã có đủ số đo |
| `customer2@rentwear.test` | `Customer@123` | CUSTOMER | Hồ sơ chưa có số đo |
| `locked@rentwear.test` | `Customer@123` | CUSTOMER, LOCKED | Login phải ra `ACCOUNT_LOCKED` |

## 8. Gợi ý chia việc

**Chi tiết từng phần để đưa cho AI:** `claude/auth-1-security-database.md` (Dương), `claude/auth-2-api-backend.md` (Hiếu), `claude/auth-3-frontend-nen.md` (Việt Anh), `claude/auth-4-frontend-trang.md` (Tiến Đạt: Login, Register, Forgot; Minh Tuấn: Reset, Profile, ChangePassword). Mục này chỉ là tóm tắt.

**Thỏa thuận chung ngày 1 (để làm song song không chờ nhau):**
- Backend: package `com.rentwear.security` (Dương), `com.rentwear.user` (Entity/Repository: Dương; `MeController` + service hồ sơ: Hiếu), `com.rentwear.auth` (Hiếu). Dương cung cấp: `User`, `UserRepository` (`findByEmail`, `existsByEmail`), bean `PasswordEncoder`, `TokenService.createToken(User) → String` và `TokenService.expiresInSeconds() → long`. Lấy id user hiện tại trong controller: `@AuthenticationPrincipal Jwt jwt` → `Long.valueOf(jwt.getSubject())`
- Frontend: `api/client.js` export `api.get(path)`, `api.post(path, body)`, `api.put(path, body)` → trả data (204 thì `null`), lỗi thì ném `ApiError` có `status`, `code`, `message`. Giữ `apiGet` cũ để Home không vỡ. `useAuth()` trả `{ user, loading, login(authResponse), logout(), setUser(user) }`

### Dương: Spring Security + bảng users
1. **PR 1 (ngày 1, merge sớm nhất vì cả nhóm chờ):** `V5__create_users.sql`, `db/seed/V6__seed_users.sql`, `User`, `Role`, `UserStatus`, `UserRepository`. Chưa thêm Security vào pom ở PR này
2. **PR 2 (ngày 2):**
   - pom: `spring-boot-starter-security-oauth2-resource-server` (Boot 4 đổi tên từ `spring-boot-starter-oauth2-resource-server`, kéo theo starter-security), test: `spring-boot-starter-security-test`
   - `SecurityConfig`: stateless, tắt CSRF/formLogin/httpBasic, `cors()` mặc định, luật đường dẫn đúng mục 2, bean `BCryptPasswordEncoder`
   - `TokenService`: `NimbusJwtEncoder`/`NimbusJwtDecoder` với khóa bí mật HS256. Khi ký phải đặt header `MacAlgorithm.HS256` (mặc định là RS256 sẽ lỗi). Map claim `role` → quyền `ROLE_<role>` bằng `JwtAuthenticationConverter`
   - Entry point 401 + AccessDeniedHandler 403 trả JSON lỗi chung. Gắn entry point cả vào `oauth2ResourceServer(...)`, nếu không token hết hạn sẽ trả 401 body rỗng
   - Cấu hình `app.jwt.secret`, `app.jwt.expiration-minutes`, `app.frontend-url`
   - `/api/staff/ping`, `/api/admin/ping`
   - Sửa `ProductControllerTest` (`@WebMvcTest` sẽ nạp Security và hỏng). `./mvnw test` phải xanh trước khi merge
3. Ngày 4: chạy checklist mục 8.5 cùng cả nhóm

### Hiếu: API auth + hồ sơ
1. Ngày 1: các DTO + annotation validation đúng mục 4 (`RegisterRequest`, `LoginRequest`, `AuthResponse`, `UserResponse`, `MeasurementsDto`, `UpdateProfileRequest`, `ChangePasswordRequest`, `ForgotPasswordRequest`, `ResetPasswordRequest`)
2. Sau PR 1 của Dương: khung `AuthService`, hàm chuyển `User` → `UserResponse`
3. Sau PR 2 của Dương: register, login → `GET /api/me`, `PUT /api/me` → `PUT /api/me/password`
4. Ngày 3: `PasswordResetToken` + repository, forgot/reset password, ghi log link
5. Lưu Postman collection vào `docs/postman/auth.postman_collection.json` để frontend test

### Việt Anh: frontend nền (router, AuthContext, route bảo vệ, layout dashboard)
1. Ngày 1 (merge sớm, người làm trang cần): cài `react-router-dom@6`; chuyển `App.jsx` từ `pushState` + `*.html` sang `<Routes>` với đường dẫn mục 2; **bỏ form login giả có ô chọn vai trò** và danh sách user giả; viết `api/client.js` (token helpers, `api.*`, `ApiError`, xử lý 401/403 theo mục 1); khung `AuthContext`
2. Ngày 2: `AuthProvider` gọi `GET /api/me` khi mở web (`loading = true` cho tới khi xong, để route bảo vệ không nhảy về login nhầm); `RequireAuth`, `RequireRole`, `GuestOnly`; trang 403, trang 404
3. Ngày 3: `DashboardLayout` (sidebar + vùng nội dung) cho `/staff/*` và `/admin/*`, trang trống tạm; Header: chưa đăng nhập hiện nút "Đăng nhập", đã đăng nhập hiện tên + menu (Hồ sơ, Đổi mật khẩu, Trang quản lý nếu STAFF/ADMIN, Đăng xuất)
- Phụ thuộc: test thật cần login + `/api/me` của Hiếu. Trước đó có thể giả lập user trong `AuthContext` để làm route bảo vệ

### Các trang: Tiến Đạt (Login, Register, Forgot + `validators.js`) + Minh Tuấn (Reset, Profile, ChangePassword)
1. Ngày 1–2 (không cần API): giao diện 6 trang `LoginPage`, `RegisterPage`, `ForgotPasswordPage`, `ResetPasswordPage`, `ProfilePage` (thông tin + 5 ô số đo), `ChangePasswordPage`, dùng style `flows.css` có sẵn; `utils/validators.js` đúng quy tắc mục 4; nút bị khóa khi đang gửi
2. Ngày 2–3: nối API qua `api.*` và `useAuth()` của người frontend nền. Hiện lỗi theo `code`: `EMAIL_EXISTS` dưới ô email, `WRONG_PASSWORD` dưới ô mật khẩu hiện tại, còn lại hiện `message` ở đầu form. Đọc `?token=` cho trang reset, `?reason=expired` cho trang login
- Phụ thuộc: `client.js` + `useAuth` của frontend nền (ngày 1), API của Hiếu (ngày 2–3)

### 8.5 Checklist ghép (ngày 4)
1. Không token: `GET /api/categories`, `GET /api/products?sort=popular`, một ảnh `/images/products/...` → 200
2. Không token: `GET /api/me` → 401 `UNAUTHORIZED` dạng JSON
3. Customer: `GET /api/me` → 200; `/api/staff/ping` → 403 `FORBIDDEN`
4. Staff: `/api/staff/ping` 200, `/api/admin/ping` 403. Admin: cả hai 200
5. Login `locked@` → 403 `ACCOUNT_LOCKED`; sai mật khẩu → 401 `INVALID_CREDENTIALS`
6. Đăng ký `Customer@RentWear.test` (viết hoa) → 409 `EMAIL_EXISTS`
7. Sửa 1 ký tự trong token → 401; đặt `expiration-minutes: 1`, chờ 1 phút → 401 và frontend tự về `/login?reason=expired`
8. Quên mật khẩu → lấy link trong log → đặt lại → đăng nhập bằng mật khẩu mới; mở lại link cũ → 400 `INVALID_RESET_TOKEN`
9. Từ frontend 5173 gọi `GET /api/me` có token: không lỗi CORS

## 9. Ngoài phạm vi (để sau)
- Gửi email thật (quên mật khẩu, xác thực email khi đăng ký)
- Màn hình admin khóa/mở khóa tài khoản, đổi role, tạo tài khoản nhân viên (Iter3). Iter1 chỉ có cột `status` + kiểm tra lúc login
- Refresh token, "ghi nhớ đăng nhập", lưu token trong cookie httpOnly
- Thu hồi token cũ khi đổi/đặt lại mật khẩu hoặc đăng xuất (token cũ vẫn dùng được tới khi hết hạn)
- Đổi email, đăng nhập Google, xác thực 2 lớp
- Chặn đăng nhập sai nhiều lần, giới hạn số lần gọi forgot-password, captcha
- Ảnh đại diện
- Thuật toán gợi ý size từ số đo (đi cùng "Bảng size" ở Iter4); Iter1 chỉ lưu số đo
- Job dọn token reset đã hết hạn

## 10. Đã chốt (Claude đề xuất, Dương duyệt 07/12/2026)

| # | Lựa chọn | Lý do |
|---|---|---|
| 1 | Thư viện JWT: `spring-boot-starter-security-oauth2-resource-server` (Nimbus), không dùng jjwt | Có sẵn trong Spring Boot 4, tự kiểm chữ ký và hạn token, không phải tự viết filter; tránh lệch phiên bản Jackson giữa jjwt và Boot 4 |
| 2 | Role và user id đọc từ token, không truy vấn DB mỗi request | Ít code, đúng kiểu stateless. Hệ quả: đổi role/khóa tài khoản chỉ có hiệu lực sau khi token cũ hết hạn (chấp nhận được vì quản lý tài khoản ở Iter3) |
| 3 | Token hạn 24 giờ, không có refresh token | Đơn giản cho Iter1; đủ dài để dev không phải đăng nhập liên tục |
| 4 | Frontend lưu token ở `localStorage`, chỉ lưu token | Mở lại tab vẫn còn đăng nhập. Rủi ro XSS chấp nhận ở mức đồ án; cookie httpOnly để sau |
| 5 | Đăng ký xong trả token luôn (201 + `AuthResponse`) | Bớt một bước cho khách; chưa có xác thực email nên không có lý do bắt đăng nhập lại |
| 6 | SĐT bắt buộc khi đăng ký, **không unique**, chỉ nhận di động VN 10 số | Cửa hàng cần liên lạc khi giao/nhận đồ; người nhà có thể dùng chung số |
| 7 | Mật khẩu 8–64 ký tự, có chữ và số, chỉ ký tự ASCII không dấu | BCrypt chỉ dùng 72 byte đầu và Spring Security báo lỗi khi vượt; giới hạn ASCII 64 ký tự thì không bao giờ vượt |
| 8 | Email lưu chữ thường (DB có CHECK), không đổi được ở Iter1 | Tránh trùng do khác hoa thường; đổi email cần xác thực email, để sau |
| 9 | Số đo là 5 cột `INT` trong `users`, JSON gom thành `measurements` | Quan hệ 1–1, không cần bảng riêng; số nguyên đủ chính xác để gợi ý size |
| 10 | Khoảng số đo: cao 100–220, nặng 30–200, ngực 50–160, eo 40–150, hông 50–170 | Phủ người lớn và thiếu niên, chặn nhập nhầm đơn vị (vd 1.6 m). Trẻ nhỏ thuê qua tài khoản bố mẹ |
| 11 | Thêm cột `status` (ACTIVE/LOCKED) ngay ở V5, login kiểm tra | Tránh phải thêm migration ở Iter3; chỉ tốn vài dòng code |
| 12 | Thêm `address` (không bắt buộc) vào hồ sơ | Iter2 checkout cần địa chỉ giao đồ, lấy sẵn từ hồ sơ |
| 13 | Token reset: chỉ lưu SHA-256, hạn 30 phút, dùng 1 lần, tạo mới thì hủy token cũ; forgot luôn trả 204 | Lộ DB không dùng được token; không lộ email nào đã đăng ký |
| 14 | Sai mật khẩu hiện tại khi đổi mật khẩu trả **400** `WRONG_PASSWORD`, không phải 401 | Frontend coi 401 là hết phiên và đăng xuất; trả 401 ở đây sẽ đăng xuất nhầm |
| 15 | Seed tài khoản đặt `db/seed/V6__seed_users.sql`, băm bằng `pgcrypto`; migration tiếp theo là V7 | Flyway dùng chung số version giữa hai thư mục; pgcrypto tránh dán hash tay sai |
| 16 | Chỉ GET danh mục/sản phẩm là public; API quản lý đặt dưới `/api/staff/**`, `/api/admin/**`; ADMIN vào được `/api/staff/**` | Luật phân quyền theo tiền tố, dễ đọc, không phải liệt kê từng method |
| 17 | Frontend dùng `react-router-dom@6`, bỏ đường dẫn `*.html` và form login giả trong `App.jsx` | Cần route lồng nhau và route bảo vệ; v6 ổn định với React 18 + Vite 5 đang dùng |
| 18 | Có `/api/staff/ping`, `/api/admin/ping` tạm thời | Test được phân quyền ngay khi chưa có API staff/admin thật |
