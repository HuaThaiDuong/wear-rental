import { SORTS } from "../../utils/catalog.js";

export default function SortBar({ value, onChange }) {
  return (
    <div className="sort-bar" role="group" aria-label="Sắp xếp sản phẩm">
      <span className="sort-bar__label">Sắp xếp theo</span>
      <div className="sort-bar__options">
        {SORTS.map((option) => {
          const active = value === option.value;
          return (
            <button
              key={option.value}
              type="button"
              className={`sort-bar__btn${active ? " is-active" : ""}`}
              aria-pressed={active}
              onClick={() => !active && onChange(option.value)}
            >
              {option.label}
            </button>
          );
        })}
      </div>
    </div>
  );
}
