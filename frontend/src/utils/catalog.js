import { formatVND } from "./format.js";

// Nhãn tiếng Việt theo contract products mục 7
export const SIZES = [
  { value: "XS", label: "XS" },
  { value: "S", label: "S" },
  { value: "M", label: "M" },
  { value: "L", label: "L" },
  { value: "XL", label: "XL" },
  { value: "XXL", label: "XXL" },
  { value: "FREE", label: "Free size" },
];

export const ITEM_STATUS = {
  AVAILABLE: "Sẵn sàng",
  RENTED: "Đang thuê",
  CLEANING: "Đang giặt",
  REPAIR: "Đang sửa",
  RETIRED: "Ngừng dùng",
};

export const PRODUCT_STATUS = { ACTIVE: "Đang bán", HIDDEN: "Đang ẩn" };

export const SORTS = [
  { value: "popular", label: "Phổ biến" },
  { value: "newest", label: "Mới nhất" },
  { value: "price_asc", label: "Giá thấp → cao" },
  { value: "price_desc", label: "Giá cao → thấp" },
];

const POLICY_UNITS = { DAY: "ngày", HOUR: "giờ", MINUTE: "phút", COUNT: "đơn", PERSON: "khách" };

// PolicyDto → "1.200.000đ" | "50%" | "14 ngày" | "48 giờ" | "15 phút"
export function formatPolicyValue({ value, unit }) {
  if (unit === "VND") return formatVND(value);
  if (unit === "PERCENT") return `${value}%`;
  return POLICY_UNITS[unit] ? `${value} ${POLICY_UNITS[unit]}` : String(value);
}

// Cùng quy tắc backend Slugs.slugify (contract 4.3). Chỉ để xem trước, backend mới là bản quyết định.
export function slugify(text) {
  return (text ?? "")
    .normalize("NFD")
    .replace(/\p{M}/gu, "")
    .replace(/[đĐ]/g, "d")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 150)
    .replace(/-+$/, "");
}
