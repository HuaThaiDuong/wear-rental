// Đường dẫn trang chủ mặc định theo vai trò
export function homePathFor(role) {
  if (role === "ADMIN") return "/admin";
  if (role === "STAFF") return "/staff";
  return "/";
}

// Chỉ chấp nhận đường dẫn nội bộ bắt đầu bằng "/" (không phải "//")
export function safeRedirect(value) {
  if (typeof value === "string" && value.startsWith("/") && !value.startsWith("//")) {
    return value;
  }
  return null;
}
