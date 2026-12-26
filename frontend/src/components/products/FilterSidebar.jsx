import { useEffect, useState } from "react";
import { SIZES } from "../../utils/catalog.js";
import { PRICE_PRESETS } from "../../utils/productFilters.js";

const INT_REGEX = /^\d{1,9}$/;

function toInputText(value) {
  return value == null ? "" : String(value);
}

// hideAvailable: ẩn nhóm "Tình trạng" khi đang tìm theo ngày
export default function FilterSidebar({ filters, categories = [], occasions = [], onChange, hideAvailable = false }) {
  const [minInput, setMinInput] = useState(() => toInputText(filters.minPrice));
  const [maxInput, setMaxInput] = useState(() => toInputText(filters.maxPrice));
  const [priceError, setPriceError] = useState("");

  useEffect(() => {
    setMinInput(toInputText(filters.minPrice));
    setMaxInput(toInputText(filters.maxPrice));
    setPriceError("");
  }, [filters.minPrice, filters.maxPrice]);

  const toggleSize = (sizeValue) => {
    const exists = filters.sizes.includes(sizeValue);
    const nextRaw = exists
      ? filters.sizes.filter((s) => s !== sizeValue)
      : [...filters.sizes, sizeValue];
    const next = SIZES.map((s) => s.value).filter((v) => nextRaw.includes(v));
    onChange({ sizes: next });
  };

  const handlePresetClick = (preset) => {
    setPriceError("");
    const isActive =
      filters.minPrice === preset.minPrice && filters.maxPrice === preset.maxPrice;
    if (isActive) {
      onChange({ minPrice: null, maxPrice: null });
    } else {
      onChange({ minPrice: preset.minPrice, maxPrice: preset.maxPrice });
    }
  };

  const handlePriceSubmit = (event) => {
    event.preventDefault();
    const minTrim = minInput.trim();
    const maxTrim = maxInput.trim();

    if (minTrim !== "" && !INT_REGEX.test(minTrim)) {
      setPriceError("Giá từ phải là số nguyên không âm");
      return;
    }
    if (maxTrim !== "" && !INT_REGEX.test(maxTrim)) {
      setPriceError("Giá đến phải là số nguyên không âm");
      return;
    }

    const minVal = minTrim === "" ? null : Number(minTrim);
    const maxVal = maxTrim === "" ? null : Number(maxTrim);

    if (minVal != null && maxVal != null && minVal > maxVal) {
      setPriceError("Giá tối thiểu không được lớn hơn giá tối đa");
      return;
    }

    setPriceError("");
    onChange({ minPrice: minVal, maxPrice: maxVal });
  };

  return (
    <div className="filter-sidebar">
      {categories.length > 0 && (
        <section className="filter-group" aria-labelledby="filter-cat-title">
          <h3 id="filter-cat-title" className="filter-group__title">Danh mục</h3>
          <div className="filter-choice-list" role="radiogroup" aria-label="Danh mục">
            <button
              type="button"
              role="radio"
              aria-checked={filters.category === ""}
              className={`filter-choice${filters.category === "" ? " is-active" : ""}`}
              onClick={() => filters.category !== "" && onChange({ category: "" })}
            >
              Tất cả
            </button>
            {categories.map((cat) => {
              const active = filters.category === cat.slug;
              return (
                <button
                  key={cat.slug}
                  type="button"
                  role="radio"
                  aria-checked={active}
                  className={`filter-choice${active ? " is-active" : ""}`}
                  onClick={() => !active && onChange({ category: cat.slug })}
                >
                  {cat.name}
                </button>
              );
            })}
          </div>
        </section>
      )}

      {occasions.length > 0 && (
        <section className="filter-group" aria-labelledby="filter-occ-title">
          <h3 id="filter-occ-title" className="filter-group__title">Dịp sử dụng</h3>
          <div className="filter-choice-list" role="radiogroup" aria-label="Dịp sử dụng">
            <button
              type="button"
              role="radio"
              aria-checked={filters.occasion === ""}
              className={`filter-choice${filters.occasion === "" ? " is-active" : ""}`}
              onClick={() => filters.occasion !== "" && onChange({ occasion: "" })}
            >
              Tất cả
            </button>
            {occasions.map((occ) => {
              const active = filters.occasion === occ.slug;
              return (
                <button
                  key={occ.slug}
                  type="button"
                  role="radio"
                  aria-checked={active}
                  className={`filter-choice${active ? " is-active" : ""}`}
                  onClick={() => !active && onChange({ occasion: occ.slug })}
                >
                  {occ.name}
                </button>
              );
            })}
          </div>
        </section>
      )}

      <section className="filter-group" aria-labelledby="filter-size-title">
        <h3 id="filter-size-title" className="filter-group__title">Size</h3>
        <div className="filter-size-grid">
          {SIZES.map((s) => {
            const checked = filters.sizes.includes(s.value);
            return (
              <label key={s.value} className={`filter-check${checked ? " is-checked" : ""}`}>
                <input
                  type="checkbox"
                  checked={checked}
                  onChange={() => toggleSize(s.value)}
                />
                <span>{s.label}</span>
              </label>
            );
          })}
        </div>
      </section>

      <section className="filter-group" aria-labelledby="filter-price-title">
        <h3 id="filter-price-title" className="filter-group__title">Khoảng giá (theo ngày)</h3>
        <div className="filter-presets">
          {PRICE_PRESETS.map((preset) => {
            const active =
              filters.minPrice === preset.minPrice && filters.maxPrice === preset.maxPrice;
            return (
              <button
                key={preset.key}
                type="button"
                className={`filter-preset${active ? " is-active" : ""}`}
                aria-pressed={active}
                onClick={() => handlePresetClick(preset)}
              >
                {preset.label}
              </button>
            );
          })}
        </div>

        <form className="filter-price-form" onSubmit={handlePriceSubmit} noValidate>
          <div className="filter-price-inputs">
            <input
              type="text"
              inputMode="numeric"
              aria-label="Giá tối thiểu (VND)"
              placeholder="Từ (đ)"
              value={minInput}
              onChange={(e) => {
                setMinInput(e.target.value);
                if (priceError) setPriceError("");
              }}
            />
            <span className="filter-price-sep" aria-hidden="true">–</span>
            <input
              type="text"
              inputMode="numeric"
              aria-label="Giá tối đa (VND)"
              placeholder="Đến (đ)"
              value={maxInput}
              onChange={(e) => {
                setMaxInput(e.target.value);
                if (priceError) setPriceError("");
              }}
            />
          </div>
          {priceError && (
            <p className="filter-price-error" role="alert">{priceError}</p>
          )}
          <button type="submit" className="filter-apply">Áp dụng</button>
        </form>
      </section>

      {!hideAvailable && (
        <section className="filter-group" aria-labelledby="filter-avail-title">
          <h3 id="filter-avail-title" className="filter-group__title">Tình trạng</h3>
          <label className="filter-check filter-check--full">
            <input
              type="checkbox"
              checked={filters.available}
              onChange={(e) => onChange({ available: e.target.checked })}
            />
            <span>Chỉ hiện đồ còn sẵn</span>
          </label>
        </section>
      )}
    </div>
  );
}
