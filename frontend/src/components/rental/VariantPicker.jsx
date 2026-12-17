import { useState } from "react";
import Modal from "../Modal.jsx";
import { SIZES } from "../../utils/catalog.js";

// variants: [{ size, color, itemCount }] (API đã xếp thứ tự). variant: biến thể đang chọn hoặc null. sizeChart: URL ảnh bảng size, có thể không có.
export default function VariantPicker({ variants, size, variant, quantity, maxQuantity, sizeChart, onSize, onColor, onQuantity }) {
  const [chartOpen, setChartOpen] = useState(false);
  const sizes = SIZES.filter((s) => variants.some((v) => v.size === s.value));
  const ofSize = variants.filter((v) => v.size === size);

  return (
    <>
      <div className="detail-row detail-row--stack" role="group" aria-label="Size">
        <span className="detail-row__label">Size</span>
        <div className="picker__options">
          {sizes.map((s) => (
            <button
              type="button"
              key={s.value}
              className={`picker__btn${s.value === size ? " is-active" : ""}`}
              aria-pressed={s.value === size}
              onClick={() => onSize(s.value)}
            >
              {s.label}
            </button>
          ))}
          {sizeChart && (
            <button type="button" className="picker__chart" onClick={() => setChartOpen(true)}>Bảng size</button>
          )}
        </div>
      </div>
      <Modal open={chartOpen} title="Bảng size" onClose={() => setChartOpen(false)}>
        <img className="size-chart" src={sizeChart} alt="Bảng size" />
      </Modal>

      {ofSize.some((v) => v.color) && (
        <div className="detail-row detail-row--stack" role="group" aria-label="Màu">
          <span className="detail-row__label">Màu</span>
          <div className="picker__options">
            {ofSize.map((v) => (
              <button
                type="button"
                key={v.color ?? ""}
                className={`picker__btn${v === variant ? " is-active" : ""}`}
                aria-pressed={v === variant}
                onClick={() => onColor(v.color)}
              >
                {v.color ?? "Mặc định"}
              </button>
            ))}
          </div>
        </div>
      )}

      {variant && (
        <div className="detail-row" role="group" aria-label="Số lượng">
          <span className="detail-row__label">Số lượng</span>
          <div className="picker__options">
            <div className="picker__stepper">
              <button type="button" aria-label="Giảm" disabled={quantity <= 1} onClick={() => onQuantity(quantity - 1)}>
                −
              </button>
              <span className="picker__qty" aria-live="polite">{quantity}</span>
              <button type="button" aria-label="Tăng" disabled={quantity >= maxQuantity} onClick={() => onQuantity(quantity + 1)}>
                +
              </button>
            </div>
            <small className="detail-muted">Tối đa {maxQuantity} bộ</small>
          </div>
        </div>
      )}
    </>
  );
}
