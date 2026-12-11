import { useState } from "react";
import { api } from "../../api/client.js";
import { ITEM_STATUS, SIZES } from "../../utils/catalog.js";
import "../../styles/forms.css";
import "../../styles/admin-catalog.css";

// Nhãn size lấy từ catalog.js (ví dụ FREE -> "Free size")
const SIZE_LABELS = Object.fromEntries(SIZES.map((s) => [s.value, s.label]));

// Các trạng thái nhân viên được phép chọn thủ công (loại bỏ RENTED)
const EDITABLE_STATUSES = Object.entries(ITEM_STATUS).filter(([key]) => key !== "RENTED");

const dateFormatter = new Intl.DateTimeFormat("vi-VN", {
  timeZone: "Asia/Ho_Chi_Minh",
  day: "2-digit",
  month: "2-digit",
  year: "numeric",
});

function formatDateVN(iso) {
  return iso ? dateFormatter.format(new Date(iso)) : "—";
}

function validateAddForm({ size, color, quantity }) {
  const errors = {};
  if (!SIZES.some((s) => s.value === size)) {
    errors.size = "Size không hợp lệ";
  }
  if (color.trim().length > 30) {
    errors.color = "Màu tối đa 30 ký tự";
  }
  const rawQty = String(quantity).trim();
  const parsedQty = Number(rawQty);
  if (!/^\d+$/.test(rawQty) || !Number.isInteger(parsedQty) || parsedQty < 1 || parsedQty > 20) {
    errors.quantity = "Số lượng từ 1 đến 20";
  }
  return errors;
}

export default function ProductItemsTable({ productId, items = [], onItemsChange }) {
  const [hideRetired, setHideRetired] = useState(true);
  const [updatingIds, setUpdatingIds] = useState({});
  const [rowErrors, setRowErrors] = useState({});

  const [size, setSize] = useState("M");
  const [color, setColor] = useState("");
  const [quantity, setQuantity] = useState("1");
  const [formErrors, setFormErrors] = useState({});
  const [formAlert, setFormAlert] = useState("");
  const [formInfo, setFormInfo] = useState("");
  const [adding, setAdding] = useState(false);

  // Tóm tắt không tính các bộ đã ngừng dùng (RETIRED)
  const activeItems = items.filter((item) => item.status !== "RETIRED");
  const availableCount = activeItems.filter((item) => item.status === "AVAILABLE").length;
  const visibleItems = hideRetired ? activeItems : items;

  // Khóa toàn bộ thao tác khi đang có request thêm hoặc đổi trạng thái
  const busy = adding || Object.values(updatingIds).some(Boolean);

  const handleStatusChange = async (item, nextStatus) => {
    if (busy || nextStatus === item.status) return;

    setUpdatingIds((prev) => ({ ...prev, [item.id]: true }));
    try {
      const updated = await api.patch(`/staff/products/${productId}/items/${item.id}`, {
        status: nextStatus,
      });
      // Xóa lỗi dòng cũ nếu đổi thành công
      setRowErrors((prev) => {
        if (!prev[item.id]) return prev;
        const copy = { ...prev };
        delete copy[item.id];
        return copy;
      });
      onItemsChange(items.map((it) => (it.id === updated.id ? updated : it)));
    } catch (error) {
      setRowErrors((prev) => ({
        ...prev,
        [item.id]: error?.message || "Không thể đổi trạng thái bộ đồ.",
      }));
    } finally {
      setUpdatingIds((prev) => ({ ...prev, [item.id]: false }));
    }
  };

  const handleAdd = async () => {
    if (busy) return;

    setFormAlert("");
    setFormInfo("");

    const errors = validateAddForm({ size, color, quantity });
    setFormErrors(errors);
    if (Object.keys(errors).length > 0) return;

    const trimmedColor = color.trim();
    const payload = {
      size,
      color: trimmedColor === "" ? null : trimmedColor,
      quantity: Number(String(quantity).trim()),
    };

    setAdding(true);
    try {
      const created = await api.post(`/staff/products/${productId}/items`, payload);
      onItemsChange([...items, ...created]);
      setColor("");
      setQuantity("1");
      setFormErrors({});
      setFormInfo(`Đã thêm ${created.length} bộ: ${created.map((it) => it.code).join(", ")}`);
    } catch (error) {
      setFormAlert(error?.message || "Không thể thêm bộ đồ. Vui lòng thử lại.");
    } finally {
      setAdding(false);
    }
  };

  const handleFormKeyDown = (event) => {
    if (event.key === "Enter" && event.target.tagName === "INPUT") {
      event.preventDefault();
      handleAdd();
    }
  };

  return (
    <section className="card">
      <div className="cardh">
        <h2>Bộ đồ trong kho</h2>
      </div>
      <div className="items-bar">
        <span className="items-summary">
          {activeItems.length} bộ · {availableCount} sẵn sàng
        </span>
        <label className="items-toggle">
          <input
            type="checkbox"
            checked={hideRetired}
            onChange={(e) => setHideRetired(e.target.checked)}
          />
          Ẩn bộ ngừng dùng
        </label>
      </div>

      {items.length === 0 ? (
        <p className="items-empty">Chưa có bộ đồ nào. Thêm bộ đầu tiên ở form bên dưới.</p>
      ) : visibleItems.length === 0 ? (
        <p className="items-empty">Tất cả bộ đồ đang ở trạng thái ngừng dùng.</p>
      ) : (
        <div className="items-table-wrap">
          <table className="t">
            <thead>
              <tr>
                <th>Mã tem</th>
                <th>Size</th>
                <th>Màu</th>
                <th>Trạng thái</th>
                <th>Ngày thêm</th>
              </tr>
            </thead>
            <tbody>
              {visibleItems.map((item) => {
                const isRetired = item.status === "RETIRED";
                const rowError = rowErrors[item.id];
                return (
                  <ItemRows
                    key={item.id}
                    item={item}
                    isRetired={isRetired}
                    busy={busy}
                    rowError={rowError}
                    onStatusChange={handleStatusChange}
                  />
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      <div className="items-form" onKeyDown={handleFormKeyDown}>
        {formAlert && (
          <div className="form-alert" role="alert">
            {formAlert}
          </div>
        )}
        {formInfo && (
          <div className="form-info" role="status">
            {formInfo}
          </div>
        )}

        <div className="items-form-grid">
          <div className="items-field">
            <label htmlFor="item-add-size">Size</label>
            <select
              id="item-add-size"
              className="inp"
              value={size}
              onChange={(e) => {
                setSize(e.target.value);
                setFormErrors((prev) => ({ ...prev, size: "" }));
              }}
              aria-invalid={Boolean(formErrors.size)}
            >
              {SIZES.map((s) => (
                <option key={s.value} value={s.value}>
                  {s.label}
                </option>
              ))}
            </select>
            {formErrors.size && (
              <span className="field-error" role="alert">
                {formErrors.size}
              </span>
            )}
          </div>

          <div className="items-field">
            <label htmlFor="item-add-color">Màu</label>
            <input
              id="item-add-color"
              className="inp"
              type="text"
              placeholder="Không bắt buộc"
              value={color}
              onChange={(e) => {
                setColor(e.target.value);
                setFormErrors((prev) => ({ ...prev, color: "" }));
              }}
              aria-invalid={Boolean(formErrors.color)}
            />
            {formErrors.color && (
              <span className="field-error" role="alert">
                {formErrors.color}
              </span>
            )}
          </div>

          <div className="items-field">
            <label htmlFor="item-add-qty">Số lượng</label>
            <input
              id="item-add-qty"
              className="inp"
              type="number"
              min={1}
              max={20}
              step={1}
              value={quantity}
              onChange={(e) => {
                setQuantity(e.target.value);
                setFormErrors((prev) => ({ ...prev, quantity: "" }));
              }}
              aria-invalid={Boolean(formErrors.quantity)}
            />
            {formErrors.quantity && (
              <span className="field-error" role="alert">
                {formErrors.quantity}
              </span>
            )}
          </div>

          <div className="items-form-actions">
            <button className="btn pri sm" type="button" disabled={busy} onClick={handleAdd}>
              {adding ? "Đang thêm..." : "Thêm bộ đồ"}
            </button>
          </div>
        </div>
      </div>
    </section>
  );
}

// Tách dòng bảng để giữ key hợp lệ khi kèm dòng lỗi ngay dưới
function ItemRows({ item, isRetired, busy, rowError, onStatusChange }) {
  return (
    <>
      <tr className={isRetired ? "items-row--retired" : undefined}>
        <td>
          <b>{item.code}</b>
        </td>
        <td>{SIZE_LABELS[item.size] ?? item.size}</td>
        <td>{item.color || "—"}</td>
        <td>
          {item.status === "RENTED" ? (
            <span className="pill p-conf">{ITEM_STATUS.RENTED}</span>
          ) : (
            <select
              className="inp sm"
              aria-label={`Trạng thái ${item.code}`}
              value={item.status}
              disabled={busy}
              onChange={(e) => onStatusChange(item, e.target.value)}
            >
              {EDITABLE_STATUSES.map(([value, label]) => (
                <option key={value} value={value}>
                  {label}
                </option>
              ))}
            </select>
          )}
        </td>
        <td className="num">{formatDateVN(item.createdAt)}</td>
      </tr>
      {rowError && (
        <tr className="items-error-row">
          <td colSpan={5}>
            <span className="field-error" role="alert">
              {rowError}
            </span>
          </td>
        </tr>
      )}
    </>
  );
}
