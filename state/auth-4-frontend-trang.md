# Auth phần 4: Các trang tài khoản (Tiến Đạt + Minh Tuấn)

*Tách từ `claude/api-contract-auth.md` (v1, 07/12/2026). File này tự đủ để đưa cho AI làm. Có 6 trang, chia theo file để hai người không sửa trùng:*

| Người | Làm | Khi nào |
|---|---|---|
| **Tiến Đạt** | `utils/validators.js`, `styles/forms.css` (PR đầu tiên, Minh Tuấn dùng chung), `LoginPage`, `RegisterPage`, `ForgotPasswordPage` | Ngày 1–3 |
| **Minh Tuấn** | `ResetPasswordPage`, `ProfilePage`, `ChangePasswordPage` | Ngày 1–3 |

*Cả hai bắt đầu được khi PR 1 của phần 3 (Việt Anh) đã merge. Làm giao diện + kiểm tra form trước; nối API thật khi phần 2 (Hiếu) chạy được, khoảng ngày 2–3.*

*Khi đưa cho AI, nói rõ "chỉ làm các trang của <tên>".*

## 0. Bối cảnh
- Repo: https://github.com/HuaThaiDuong/wear-rental, thư mục `frontend/`. React 18 + Vite 5, **JSX**, `react-router-dom@6`
- Phần 3 (Việt Anh) đã có: route, file tạm cho 6 trang, `api/client.js`, `useAuth()`. Phần này chỉ thay nội dung 6 file trang
- Style: dùng class có sẵn trong `styles/flows.css` (`container flow-page`, `flow-card flow-form`, `flow-kicker`, `btn-primary`, `flow-link`) + `styles/forms.css` mới. Không thêm thư viện form/UI
- Lỗi API luôn là `{ "code": "...", "message": "..." }`, `message` tiếng Việt

## 1. Phạm vi (chỉ sửa các file này)
```
frontend/src/utils/validators.js              (Tiến Đạt)
frontend/src/styles/forms.css                 (Tiến Đạt)
frontend/src/pages/auth/LoginPage.jsx         (Tiến Đạt)
frontend/src/pages/auth/RegisterPage.jsx      (Tiến Đạt)
frontend/src/pages/auth/ForgotPasswordPage.jsx (Tiến Đạt)
frontend/src/pages/auth/ResetPasswordPage.jsx (Minh Tuấn)
frontend/src/pages/account/ProfilePage.jsx    (Minh Tuấn)
frontend/src/pages/account/ChangePasswordPage.jsx (Minh Tuấn)
```
Không sửa `App.jsx`, `api/client.js`, `auth/*`, `Header.jsx` (phần 3). Cần đổi gì ở đó thì nhờ Việt Anh.

## 2. Interface có sẵn từ phần 3
```js
import { api, ApiError } from "../../api/client.js";
// api.get("/me"), api.post("/auth/login", body), api.put("/me", body)
// trả data; 204 → null; lỗi → ném ApiError có .status, .code, .message
// mất mạng → ApiError code "NETWORK_ERROR"

import { useAuth } from "../../auth/AuthContext.jsx";
// const { user, loading, login, logout, setUser } = useAuth();
// login(authResponse): lưu token + user (không tự chuyển trang)

import { homePathFor, safeRedirect } from "../../auth/redirect.js";
// homePathFor("STAFF") → "/staff"; safeRedirect("/account/profile") → "/account/profile", safeRedirect("https://x") → null
```

## 3. API dùng ở phần này
**`UserResponse`:**
```json
{
  "id": 3, "email": "customer@rentwear.test", "fullName": "Nguyễn Minh Anh",
  "phone": "0912345678", "address": "12 Hoàng Quốc Việt, Cầu Giấy, Hà Nội", "role": "CUSTOMER",
  "measurements": { "heightCm": 160, "weightKg": 50, "bustCm": 84, "waistCm": 66, "hipCm": 90 },
  "createdAt": "2026-12-07T06:30:00Z"
}
```
`measurements` luôn là object; từng field có thể `null`. `address` có thể `null`.
**`AuthResponse`:** `{ "token": "eyJ...", "tokenType": "Bearer", "expiresIn": 86400, "user": UserResponse }`

| Gọi | Body | Thành công | Lỗi có thể gặp |
|---|---|---|---|
| `api.post("/auth/register", ...)` | `{ fullName, email, phone, password }` | 201 `AuthResponse` | `VALIDATION_ERROR` 400, `EMAIL_EXISTS` 409 |
| `api.post("/auth/login", ...)` | `{ email, password }` | 200 `AuthResponse` | `VALIDATION_ERROR` 400, `INVALID_CREDENTIALS` 401, `ACCOUNT_LOCKED` 403 |
| `api.post("/auth/forgot-password", ...)` | `{ email }` | 204 (**luôn luôn**, kể cả email không tồn tại) | `VALIDATION_ERROR` 400 |
| `api.post("/auth/reset-password", ...)` | `{ token, newPassword }` | 204 | `VALIDATION_ERROR` 400, `INVALID_RESET_TOKEN` 400 |
| `api.get("/me")` | | 200 `UserResponse` | 401 (phần 3 tự xử lý) |
| `api.put("/me", ...)` | `{ fullName, phone, address, measurements: { heightCm, weightKg, bustCm, waistCm, hipCm } }` | 200 `UserResponse` | `VALIDATION_ERROR` 400 |
| `api.put("/me/password", ...)` | `{ currentPassword, newPassword }` | 204 | `VALIDATION_ERROR` 400, `WRONG_PASSWORD` 400, `SAME_PASSWORD` 400 |

Không gửi `email`, `role` trong `PUT /me`. Ô "nhập lại mật khẩu" không gửi lên.

## 4. `utils/validators.js` (Tiến Đạt, PR đầu tiên)
Mỗi hàm nhận giá trị, trả **chuỗi lỗi** hoặc `""` nếu hợp lệ. Cùng quy tắc với backend:

| Hàm | Quy tắc | Lỗi trả về |
|---|---|---|
| `validateEmail(v)` | trim, không rỗng, ≤ 255, khớp `/^[^@\s]+@[^@\s]+\.[^@\s]+$/` | "Email không hợp lệ" |
| `validateNewPassword(v)` | khớp `/^(?=.*[A-Za-z])(?=.*\d)[\x21-\x7E]{8,64}$/` | "Mật khẩu 8–64 ký tự, gồm chữ và số, không dấu, không khoảng trắng" |
| `validateRequiredPassword(v)` | không rỗng (dùng cho login, mật khẩu hiện tại) | "Vui lòng nhập mật khẩu" |
| `validateConfirm(v, original)` | bằng `original` | "Mật khẩu nhập lại không khớp" |
| `validateFullName(v)` | trim, 2–100 ký tự | "Họ tên từ 2 đến 100 ký tự" |
| `normalizePhone(v)` | bỏ khoảng trắng và dấu chấm | (trả chuỗi đã chuẩn hóa) |
| `validatePhone(v)` | sau `normalizePhone`, khớp `/^0[35789]\d{8}$/` | "Số điện thoại không hợp lệ (10 số, bắt đầu bằng 03/05/07/08/09)" |
| `validateAddress(v)` | ≤ 255 | "Địa chỉ tối đa 255 ký tự" |
| `MEASUREMENTS` | mảng `{ key, label, unit, min, max }` theo bảng dưới | |
| `validateMeasurement(key, v)` | rỗng → hợp lệ; ngược lại số nguyên trong `[min, max]` | "<label> từ <min> đến <max> <unit>" |

| key | label | unit | min | max |
|---|---|---|---|---|
| `heightCm` | Chiều cao | cm | 100 | 220 |
| `weightKg` | Cân nặng | kg | 30 | 200 |
| `bustCm` | Vòng ngực | cm | 50 | 160 |
| `waistCm` | Vòng eo | cm | 40 | 150 |
| `hipCm` | Vòng hông | cm | 50 | 170 |

`styles/forms.css`: `.field-error` (chữ đỏ 12px dưới ô), `.form-alert` (khung đỏ nhạt đầu form), `.form-info` (khung xanh nhạt), `.form-grid` (lưới 2 cột cho số đo, 1 cột khi < 600px), ô lỗi có viền đỏ (`[aria-invalid="true"]`).

## 5. Hành vi chung của mọi form
- Kiểm tra khi bấm gửi (và khi rời ô đã từng sửa); có lỗi thì không gọi API, hiện lỗi dưới từng ô (`.field-error`, `aria-invalid`)
- Gửi: trim email/họ tên/địa chỉ, `normalizePhone`; mật khẩu **không** trim
- Đang gửi: khóa nút, chữ nút đổi thành "Đang xử lý...", không cho bấm lần hai
- Lỗi từ API: `code` có trong bảng của từng trang thì hiện dưới ô tương ứng; còn lại hiện `message` trong `.form-alert` đầu form; `NETWORK_ERROR` hiện "Không kết nối được máy chủ, vui lòng thử lại"
- Mỗi ô có `<label>`, đúng `type` (`email`, `password`, `tel`, `number`) và `autoComplete` (`email`, `current-password`, `new-password`, `name`, `tel`, `street-address`)

## 6. Trang của Tiến Đạt

### 6.1 `LoginPage` (`/login`)
- Ô: Email, Mật khẩu. Nút "Đăng nhập". Link "Quên mật khẩu?" → `/forgot-password`, "Chưa có tài khoản? Đăng ký" → `/register`
- Query `?reason=expired` → `.form-info` "Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại"; `?reset=success` → `.form-info` "Đặt lại mật khẩu thành công, vui lòng đăng nhập"
- Thành công: `login(res)` → chuyển `safeRedirect(query redirect) ?? homePathFor(res.user.role)`, `replace: true`
- Lỗi: `INVALID_CREDENTIALS`, `ACCOUNT_LOCKED` → `.form-alert` với `message`

### 6.2 `RegisterPage` (`/register`)
- Ô: Họ và tên, Email, Số điện thoại, Mật khẩu (ghi chú quy tắc dưới ô), Nhập lại mật khẩu. Nút "Đăng ký". Link "Đã có tài khoản? Đăng nhập" → `/login`
- Thành công (201): `login(res)` → chuyển `/`
- Lỗi: `EMAIL_EXISTS` → dưới ô Email

### 6.3 `ForgotPasswordPage` (`/forgot-password`)
- Ô: Email. Nút "Gửi link đặt lại"
- Thành công (204): thay form bằng thông báo "Nếu email đã đăng ký, link đặt lại mật khẩu đã được gửi." + dòng nhỏ "(Đang phát triển: link nằm trong log backend)" + link "Quay lại đăng nhập"

## 7. Trang của Minh Tuấn

### 7.1 `ResetPasswordPage` (`/reset-password?token=...`)
- Không có `token` trên URL → không hiện form; hiện "Link không hợp lệ" + link "Gửi lại link" → `/forgot-password`
- Ô: Mật khẩu mới, Nhập lại mật khẩu mới. Nút "Đặt lại mật khẩu"
- Thành công (204): chuyển `/login?reset=success`
- Lỗi: `INVALID_RESET_TOKEN` → `.form-alert` với `message` + link "Gửi lại link" → `/forgot-password`

### 7.2 `ProfilePage` (`/account/profile`, đã đăng nhập)
- Điền sẵn từ `useAuth().user` (đã lấy từ `GET /api/me` lúc mở web)
- Khối "Thông tin": Email (chỉ đọc, `disabled`, ghi chú "Chưa hỗ trợ đổi email"), Họ và tên, Số điện thoại, Địa chỉ (không bắt buộc)
- Khối "Số đo cơ thể": ghi chú "Không bắt buộc. Dùng để gợi ý size khi thuê đồ"; 5 ô `type="number" step="1"` từ `MEASUREMENTS`, đơn vị hiện cạnh ô, xếp bằng `.form-grid`
- Gửi: đủ cả form theo `PUT /me`; ô số đo trống → `null`, có giá trị → `Number(v)`; địa chỉ trống → `null`
- Thành công (200): `setUser(res)`, hiện `.form-info` "Đã lưu hồ sơ"
- Lỗi: `VALIDATION_ERROR` → `.form-alert`

### 7.3 `ChangePasswordPage` (`/account/password`, đã đăng nhập)
- Ô: Mật khẩu hiện tại, Mật khẩu mới (ghi chú quy tắc), Nhập lại mật khẩu mới. Nút "Đổi mật khẩu"
- Kiểm thêm ở frontend: mật khẩu mới khác mật khẩu hiện tại ("Mật khẩu mới phải khác mật khẩu hiện tại")
- Thành công (204): xóa trắng 3 ô, hiện `.form-info` "Đã đổi mật khẩu". Vẫn đăng nhập
- Lỗi: `WRONG_PASSWORD` → dưới ô Mật khẩu hiện tại; `SAME_PASSWORD` → dưới ô Mật khẩu mới

## 8. Thứ tự làm
1. Tiến Đạt, ngày 1: `validators.js` + `forms.css`, merge ngay (Minh Tuấn cần). Trong lúc chờ, Minh Tuấn dựng giao diện 3 trang của mình
2. Ngày 1–2: cả hai làm giao diện + kiểm tra form 3 trang của mình
3. Ngày 2–3: nối API thật khi Hiếu có API (login/register trước, `/me` và đổi mật khẩu sau). Chưa có API thì để nút gửi gọi API như thật, lỗi `NETWORK_ERROR` là bình thường

**Xong khi:** `timeout 300 npm run build` không lỗi, và thử bằng seed (`customer@rentwear.test` / `Customer@123`, `customer2@rentwear.test` / `Customer@123` chưa có số đo, `locked@rentwear.test` / `Customer@123` bị khóa):
- Tiến Đạt: đăng ký tài khoản mới → vào thẳng trang chủ đã đăng nhập; đăng ký lại cùng email viết hoa → lỗi dưới ô Email; login sai → `.form-alert`; login `locked@` → thông báo bị khóa; vào `/account/profile` khi chưa đăng nhập → login xong quay lại đúng trang; quên mật khẩu → hiện thông báo đã gửi, link xuất hiện trong log backend
- Minh Tuấn: mở link reset trong log backend → đặt lại → về login có thông báo → đăng nhập bằng mật khẩu mới; mở lại link cũ → lỗi + link gửi lại; mở `/reset-password` không có token → "Link không hợp lệ"; `customer2@` nhập 5 số đo → lưu → F5 vẫn còn; xóa một ô → lưu → ô đó trống; nhập chiều cao 300 → lỗi dưới ô, không gọi API; đổi mật khẩu sai mật khẩu hiện tại → lỗi dưới ô, **không bị đăng xuất**; đổi đúng → đăng xuất, đăng nhập bằng mật khẩu mới được

## 9. Cách làm với AI (Claude Code)
*Áp dụng khi dùng Claude Code hoặc AI khác làm theo nhiều bước. Tự code tay thì chỉ cần giữ phạm vi file và tên nhánh.*
- Đọc file này, `api/client.js`, `auth/AuthContext.jsx`, `styles/flows.css` trước khi sửa. Chỉ sửa file của mình ở mục 1. Cần sửa file ngoài phạm vi thì dừng, ghi vào `state/auth-4/progress.md` mục "Cần người khác" và báo người phụ trách
- Ghi kết quả từng bước ra `./state/auth-4/` (thư mục `state/` đã gitignore) thay vì giữ trong context: trang nào xong, output build rút gọn, kết quả từng mục kiểm tra
- `state/auth-4/progress.md`: đã xong gì, đang làm gì, bước tiếp theo. Đọc lại đầu mỗi phiên và sau mỗi lần compact/reset
- `state/auth-4/run.log`: mỗi bước xong ghi một dòng `thời gian | bước | kết quả`. Bị ngắt thì làm tiếp từ bước cuối trong log, không làm lại
- Việc lặp lại (vd kiểm tra hàm trong `validators.js` với nhiều giá trị) thì viết thành script trong `skills/<tên>/` kèm `SKILL.md`, chạy bằng `node`. Không sửa `skills/SKILL.md` đang có
- Chạy lệnh có giới hạn: `timeout 300 npm run build`; `npm run dev` chạy nền và tắt sau khi thử xong
- Nhánh: Tiến Đạt `feature/auth-pages-dat`, Minh Tuấn `feature/auth-pages-tuan`. Không push thẳng `main`; PR cần một người khác review
