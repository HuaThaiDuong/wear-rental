import { formatDate, todayVN } from "../utils/dates.js";
import { formatDateTime } from "../utils/format.js";

// Giờ VN. Hôm nay: "15:03". Ngày khác: "29/12 15:03", dateOnly thì "29/12"
export function chatTime(instant, dateOnly = false) {
  const full = formatDateTime(instant); // "30/12/2026 15:03"
  const [date, time] = full.split(" ");
  if (date === formatDate(todayVN())) return time;
  return dateOnly ? date.slice(0, 5) : `${date.slice(0, 5)} ${time}`;
}

export const initials = (name = "") =>
  name.trim().split(/\s+/).slice(-2).map((part) => part[0]).join("").toUpperCase() || "?";
