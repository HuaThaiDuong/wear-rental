import { activeChips } from "../../utils/productFilters.js";
import "../../styles/products-filters.css";

// Hàng chip bộ lọc đang bật (products-6 mục 3). Không có chip → không hiện gì
export default function ActiveFilters({ filters, categories, occasions, onChange, onClearAll }) {
  const chips = activeChips(filters, { categories, occasions });
  if (chips.length === 0) return null;

  return (
    <div className="active-filters">
      {chips.map((chip) => (
        <span className="filter-chip" key={chip.key}>
          {chip.label}
          <button type="button" aria-label={`Bỏ lọc ${chip.label}`} onClick={() => onChange(chip.patch)}>
            ×
          </button>
        </span>
      ))}
      {chips.length >= 2 && (
        <button type="button" className="filter-clear" onClick={onClearAll}>
          Xóa tất cả
        </button>
      )}
    </div>
  );
}
