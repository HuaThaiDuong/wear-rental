// Ngày thuê dạng "YYYY-MM-DD", không có giờ (contract mục 0, 15.1).
// Chỉ tính bằng số năm/tháng/ngày qua Date.UTC, không dùng new Date("YYYY-MM-DD")
// (chuỗi đó bị hiểu là 0h UTC, sang giờ VN dễ lệch ngày).

const DAY_MS = 86400000;
// ponytail: Việt Nam cố định UTC+7, không có giờ mùa hè
export const VN_OFFSET_MS = 7 * 3600000;

function toDayNumber(iso) {
  const [y, m, d] = iso.split("-").map(Number);
  return Date.UTC(y, m - 1, d) / DAY_MS;
}

function fromDayNumber(n) {
  return new Date(n * DAY_MS).toISOString().slice(0, 10);
}

// "2026-12-14" theo giờ VN (0h–7h sáng VN vẫn là hôm qua theo UTC)
export function todayVN(now = Date.now()) {
  return new Date(now + VN_OFFSET_MS).toISOString().slice(0, 10);
}

// addDays("2026-12-30", 3) → "2027-01-02"; n âm thì lùi ngày
export function addDays(iso, n) {
  return fromDayNumber(toDayNumber(iso) + n);
}

// Ngày trên URL do người dùng sửa được: sai dạng hoặc không có thật (31/02) thì null
export function readDate(s) {
  return /^[1-9]\d{3}-\d{2}-\d{2}$/.test(s ?? "") && addDays(s, 0) === s ? s : null;
}

// Số ngày b − a
export function diffDays(a, b) {
  return toDayNumber(b) - toDayNumber(a);
}

// Nhận 20/12, trả 22/12 → 3 ngày (giữ lịch cả ngày nhận lẫn ngày trả)
export function rentalDays(start, end) {
  return diffDays(start, end) + 1;
}

// "2026-12-20" → "20/12/2026"
export function formatDate(iso) {
  if (!iso) return "";
  const [y, m, d] = iso.split("-");
  return `${d}/${m}/${y}`;
}

// "2026-12-20" → "20/12"
export function formatDateShort(iso) {
  if (!iso) return "";
  const [, m, d] = iso.split("-");
  return `${d}/${m}`;
}

// Lịch tháng: 6 tuần × 7 ô, tuần bắt đầu Thứ Hai.
// Ô trong tháng là chuỗi "YYYY-MM-DD", ô ngoài tháng là null. month tính từ 1.
export function monthGrid(year, month) {
  const first = Date.UTC(year, month - 1, 1) / DAY_MS;
  const daysInMonth = new Date(Date.UTC(year, month, 0)).getUTCDate();
  const lead = (new Date(first * DAY_MS).getUTCDay() + 6) % 7; // Thứ Hai = 0
  const weeks = [];
  for (let w = 0; w < 6; w++) {
    const week = [];
    for (let i = 0; i < 7; i++) {
      const day = w * 7 + i - lead;
      week.push(day >= 0 && day < daysInMonth ? fromDayNumber(first + day) : null);
    }
    weeks.push(week);
  }
  return weeks;
}
