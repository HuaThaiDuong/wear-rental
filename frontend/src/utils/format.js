import { VN_OFFSET_MS, formatDate } from "./dates.js";

// 1200000 -> "1.200.000đ"
export function formatVND(n) {
  return n.toLocaleString("vi-VN") + "đ";
}

// Thời điểm ISO-8601 UTC → "14/12/2026 15:03" theo giờ VN; null → ""
export function formatDateTime(instant) {
  if (!instant) return "";
  const vn = new Date(new Date(instant).getTime() + VN_OFFSET_MS).toISOString();
  return `${formatDate(vn.slice(0, 10))} ${vn.slice(11, 16)}`;
}
