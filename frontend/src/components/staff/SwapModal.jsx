import { useEffect, useState } from "react";
import { api } from "../../api/client.js";
import { ITEM_STATUS } from "../../utils/catalog.js";
import { isStaleOrder } from "../../utils/orders.js";
import Modal from "../Modal.jsx";

export const variantText = (line) => [line.productName, `size ${line.size}`, line.color].filter(Boolean).join(", ");

// Chọn bộ thay thế cho một dòng. Dùng trong SwapModal và ngay trong PickupModal.
// onSwapped(StaffOrderDetail), onStale(câu lỗi): đơn đã bị người khác thao tác
export function SwapPicker({ orderId, line, onSwapped, onStale, onCancel }) {
  const [options, setOptions] = useState(null); // null = đang tải
  const [itemId, setItemId] = useState(null); // null = để hệ thống tự chọn
  const [reloadKey, setReloadKey] = useState(0);
  const [error, setError] = useState("");
  const [sending, setSending] = useState(false);
  const base = `/staff/orders/${orderId}/items/${line.id}`;

  useEffect(() => {
    let cancelled = false;
    setOptions(null);
    setItemId(null);
    api.get(`${base}/swap-options`)
      .then((data) => { if (!cancelled) setOptions(data); })
      .catch((err) => {
        if (cancelled) return;
        if (isStaleOrder(err)) onStale(err.message);
        else {
          setOptions([]);
          setError(err.message);
        }
      });
    return () => { cancelled = true; };
  }, [base, reloadKey]);

  const submit = async () => {
    if (sending) return;
    setError("");
    setSending(true);
    try {
      onSwapped(await api.post(`${base}/swap`, { itemId }));
    } catch (err) {
      if (isStaleOrder(err)) {
        onStale(err.message);
        return;
      }
      setError(err.message);
      setSending(false);
      setReloadKey((k) => k + 1); // bộ vừa chọn có thể đã bị đơn khác lấy
    }
  };

  return (
    <fieldset className="ops-fieldset" disabled={sending}>
      {options === null && <p>Đang tìm bộ còn trống...</p>}
      {options?.length === 0 && !error && (
        <p>Không còn bộ nào cùng loại trống trong những ngày của đơn này.</p>
      )}
      {options?.length > 0 && (
        <div className="ops-options" role="radiogroup" aria-label={`Bộ thay cho ${line.itemCode}`}>
          {[{ itemId: null, code: "Tự chọn" }, ...options].map((o) => (
            <label key={o.itemId ?? "auto"}>
              <input
                type="radio"
                name={`swap-${line.id}`}
                checked={itemId === o.itemId}
                onChange={() => setItemId(o.itemId)}
              />
              <span>{o.code}</span>
              <small>{o.itemId == null ? "hệ thống lấy bộ đầu tiên" : ITEM_STATUS[o.status] ?? o.status}</small>
            </label>
          ))}
        </div>
      )}
      {error && <div className="form-alert" role="alert">{error}</div>}
      <div className="ops-inline-actions">
        <button type="button" className="rental-btn" onClick={onCancel}>Không đổi</button>
        <button
          type="button"
          className="rental-btn rental-btn--primary"
          disabled={!options?.length}
          onClick={submit}
        >
          {sending ? "Đang đổi..." : "Đổi bộ này"}
        </button>
      </div>
    </fieldset>
  );
}

export default function SwapModal({ orderId, line, onClose, onSwapped, onStale }) {
  return (
    <Modal open title={`Đổi bộ ${line.itemCode}`} onClose={onClose}>
      <p>{variantText(line)}</p>
      <SwapPicker orderId={orderId} line={line} onSwapped={onSwapped} onStale={onStale} onCancel={onClose} />
    </Modal>
  );
}
