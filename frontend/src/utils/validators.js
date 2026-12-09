const EMAIL_REGEX = /^[^@\s]+@[^@\s]+\.[^@\s]+$/;
const NEW_PASSWORD_REGEX = /^(?=.*[A-Za-z])(?=.*\d)[\x21-\x7E]{8,64}$/;
const PHONE_REGEX = /^0[35789]\d{8}$/;
const INTEGER_REGEX = /^-?\d+$/;

export const MEASUREMENTS = [
  { key: "heightCm", label: "Chiều cao", unit: "cm", min: 100, max: 220 },
  { key: "weightKg", label: "Cân nặng", unit: "kg", min: 30, max: 200 },
  { key: "bustCm", label: "Vòng ngực", unit: "cm", min: 50, max: 160 },
  { key: "waistCm", label: "Vòng eo", unit: "cm", min: 40, max: 150 },
  { key: "hipCm", label: "Vòng hông", unit: "cm", min: 50, max: 170 },
];

export function validateEmail(value) {
  const email = String(value ?? "").trim();
  if (!email || email.length > 255 || !EMAIL_REGEX.test(email)) {
    return "Email không hợp lệ";
  }
  return "";
}

export function validateNewPassword(value) {
  if (typeof value !== "string" || !NEW_PASSWORD_REGEX.test(value)) {
    return "Mật khẩu 8–64 ký tự, gồm chữ và số, không dấu, không khoảng trắng";
  }
  return "";
}

export function validateRequiredPassword(value) {
  if (typeof value !== "string" || value.length === 0) {
    return "Vui lòng nhập mật khẩu";
  }
  return "";
}

export function validateConfirm(value, original) {
  if (value !== original) {
    return "Mật khẩu nhập lại không khớp";
  }
  return "";
}

export function validateFullName(value) {
  const name = String(value ?? "").trim();
  if (name.length < 2 || name.length > 100) {
    return "Họ tên từ 2 đến 100 ký tự";
  }
  return "";
}

export function normalizePhone(value) {
  return String(value ?? "").replace(/[\s.]/g, "");
}

export function validatePhone(value) {
  const phone = normalizePhone(value);
  if (!PHONE_REGEX.test(phone)) {
    return "Số điện thoại không hợp lệ (10 số, bắt đầu bằng 03/05/07/08/09)";
  }
  return "";
}

export function validateAddress(value) {
  const address = String(value ?? "").trim();
  if (address.length > 255) {
    return "Địa chỉ tối đa 255 ký tự";
  }
  return "";
}

export function validateMeasurement(key, value) {
  if (value === null || value === undefined) return "";
  const raw = String(value).trim();
  if (raw === "") return "";

  const spec = MEASUREMENTS.find((item) => item.key === key);
  if (!spec) return "";

  if (!INTEGER_REGEX.test(raw)) {
    return `${spec.label} từ ${spec.min} đến ${spec.max} ${spec.unit}`;
  }

  const num = Number(raw);
  if (num < spec.min || num > spec.max) {
    return `${spec.label} từ ${spec.min} đến ${spec.max} ${spec.unit}`;
  }
  return "";
}
