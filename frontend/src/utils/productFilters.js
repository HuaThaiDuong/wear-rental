import { SIZES, SORTS } from "./catalog.js";
import { toQuery } from "./query.js";

// Bộ lọc trang /products ↔ URL ↔ API /products/search (products-6 mục 2, contract 3.1)

export const PRICE_PRESETS = [
  { key: "lt200", label: "Dưới 200K", minPrice: null, maxPrice: 199000 },
  { key: "200-500", label: "200K – 500K", minPrice: 200000, maxPrice: 500000 },
  { key: "500-1m", label: "500K – 1 triệu", minPrice: 500000, maxPrice: 1000000 },
  { key: "gt1m", label: "Trên 1 triệu", minPrice: 1000000, maxPrice: null },
];
export const LIMIT = 24;

const SIZE_VALUES = SIZES.map((s) => s.value);
const SORT_VALUES = SORTS.map((s) => s.value);

// Số nguyên ≥ min, tối đa 9 chữ số để không tràn int ở backend; sai thì null
function readInt(value, min) {
  return /^\d{1,9}$/.test(value ?? "") && Number(value) >= min ? Number(value) : null;
}

// URLSearchParams → filters. Giá trị lạ thì bỏ, để API không trả 400
export function readFilters(searchParams) {
  const get = (key) => searchParams.get(key) ?? "";
  const picked = get("sizes").split(",").map((s) => s.trim());
  let minPrice = readInt(get("minPrice"), 0);
  let maxPrice = readInt(get("maxPrice"), 0);
  if (minPrice != null && maxPrice != null && minPrice > maxPrice) minPrice = maxPrice = null;

  return {
    category: get("category").trim(),
    occasion: get("occasion").trim(),
    sizes: SIZE_VALUES.filter((v) => picked.includes(v)),
    available: get("available") === "true",
    minPrice,
    maxPrice,
    q: get("q").trim().slice(0, 100),
    sort: SORT_VALUES.includes(get("sort")) ? get("sort") : "popular",
    page: readInt(get("page"), 1) ?? 1,
  };
}

// filters → URLSearchParams cho setSearchParams, không ghi giá trị mặc định
export function filtersToSearch(filters) {
  return new URLSearchParams(
    toQuery({
      ...filters,
      sort: filters.sort === "popular" ? null : filters.sort,
      page: filters.page > 1 ? filters.page : null,
    }),
  );
}

// Đổi bất kỳ bộ lọc nào khác page → về trang 1
export function applyPatch(filters, patch) {
  const next = { ...filters, ...patch };
  if (Object.keys(patch).some((key) => key !== "page")) next.page = 1;
  return next;
}

export function toApiQuery(filters) {
  return toQuery({ ...filters, limit: LIMIT });
}

// 199000 → "199K", 1000000 → "1 triệu", 1500000 → "1,5 triệu"
export function formatPriceShort(vnd) {
  if (vnd >= 1000000) return `${(vnd / 1000000).toLocaleString("vi-VN", { maximumFractionDigits: 2 })} triệu`;
  return `${(vnd / 1000).toLocaleString("vi-VN", { maximumFractionDigits: 1 })}K`;
}

// Chip bộ lọc đang bật: [{ key, label, patch }]; patch đưa vào applyPatch để bỏ đúng chip đó
export function activeChips(filters, { categories = [], occasions = [] } = {}) {
  const { category, occasion, sizes, minPrice, maxPrice, available, q } = filters;
  const chips = [];
  if (category) {
    const label = categories.find((c) => c.slug === category)?.name ?? category;
    chips.push({ key: "category", label, patch: { category: "" } });
  }
  if (occasion) {
    const label = occasions.find((o) => o.slug === occasion)?.name ?? occasion;
    chips.push({ key: "occasion", label, patch: { occasion: "" } });
  }
  for (const size of sizes) {
    chips.push({
      key: `size-${size}`,
      label: size === "FREE" ? "Free size" : `Size ${size}`,
      patch: { sizes: sizes.filter((s) => s !== size) },
    });
  }
  if (minPrice != null || maxPrice != null) {
    const label =
      minPrice != null && maxPrice != null
        ? `${formatPriceShort(minPrice)} – ${formatPriceShort(maxPrice)}`
        : minPrice != null
          ? `Từ ${formatPriceShort(minPrice)}`
          : `Đến ${formatPriceShort(maxPrice)}`;
    chips.push({ key: "price", label, patch: { minPrice: null, maxPrice: null } });
  }
  if (available) chips.push({ key: "available", label: "Còn sẵn", patch: { available: false } });
  if (q) chips.push({ key: "q", label: `“${q}”`, patch: { q: "" } });
  return chips;
}

// Số chip, cho nút "Bộ lọc (3)"
export function countActive(filters) {
  return activeChips(filters).length;
}
