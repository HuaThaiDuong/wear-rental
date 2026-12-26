const API_BASE_URL =
  import.meta.env.VITE_API_BASE_URL ?? "http://localhost:8080/api";

export const TOKEN_KEY = "rentwear_token";

export function getToken() {
  return localStorage.getItem(TOKEN_KEY);
}

export function setToken(token) {
  localStorage.setItem(TOKEN_KEY, token);
}

export function clearToken() {
  localStorage.removeItem(TOKEN_KEY);
}

export class ApiError extends Error {
  constructor(status, code, message, retryAfterSeconds) {
    super(message);
    this.status = status;
    this.code = code;
    this.retryAfterSeconds = retryAfterSeconds; // chỉ có ở lỗi 429
  }
}

// Hàm xử lý khi token hết hạn / không hợp lệ / bị thu hồi (401), nhận mã lỗi (vd "TOKEN_REVOKED")
let unauthorizedHandler = null;

export function setUnauthorizedHandler(fn) {
  unauthorizedHandler = fn;
}

// Gắn token, gửi, đổi mọi lỗi thành ApiError. Trả Response thành công, nơi gọi tự đọc nội dung
async function send(method, path, body) {
  const headers = {};
  const init = { method, headers };

  if (body !== undefined) {
    headers["Content-Type"] = "application/json";
    init.body = JSON.stringify(body);
  }

  const token = getToken();
  if (token) {
    headers["Authorization"] = `Bearer ${token}`;
  }

  let res;
  try {
    res = await fetch(API_BASE_URL + path, init);
  } catch {
    throw new ApiError(0, "NETWORK_ERROR", "Không kết nối được máy chủ");
  }

  if (res.ok) return res;

  let code = "UNKNOWN";
  let message = `Lỗi ${res.status}`;
  let retryAfterSeconds;
  try {
    const data = await res.json();
    if (data?.code) code = data.code;
    if (data?.message) message = data.message;
    retryAfterSeconds = data?.retryAfterSeconds;
  } catch {
    // Giữ code/message mặc định nếu không đọc được JSON
  }

  // Chỉ xóa token và gọi handler khi token bị từ chối vẫn là token đang lưu. Request cũ về trễ
  // (đã đổi mật khẩu nên có token mới, hoặc đã đăng xuất) thì bỏ qua
  if (res.status === 401 && token && getToken() === token) {
    clearToken();
    if (unauthorizedHandler) unauthorizedHandler(code);
  }

  throw new ApiError(res.status, code, message, retryAfterSeconds);
}

async function request(method, path, body) {
  const res = await send(method, path, body);
  return res.status === 204 ? null : res.json();
}

// Tải file có token (Excel, PDF): thẻ <a href> thường không gửi được header Authorization
async function download(path, filename) {
  const res = await send("GET", path);
  const url = URL.createObjectURL(await res.blob());
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  document.body.append(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(url);
}

export const api = {
  get: (path) => request("GET", path),
  post: (path, body) => request("POST", path, body),
  put: (path, body) => request("PUT", path, body),
  patch: (path, body) => request("PATCH", path, body),
  del: (path) => request("DELETE", path),
  download,
};

// Giữ export apiGet cho các component ở trang chủ đang dùng
export const apiGet = api.get;
