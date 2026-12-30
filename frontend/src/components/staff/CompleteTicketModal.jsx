import { useState } from "react";
import { formatVND } from "../../utils/format.js";
import { MAINTENANCE_TYPE } from "../../utils/orders.js";
import Modal from "../Modal.jsx";
import { itemText } from "./CreateTicketModal.jsx";

const MAX_COST = 100_000_000; // cùng số với backend (CompleteTicketRequest)

// "" → null; "50000", "50.000" → 50000; không phải số nguyên trong khoảng → NaN
function parseCost(text) {
  const s = text.trim();
  if (!s) return null;
  const n = /^(\d+|\d{1,3}(\.\d{3})+)$/.test(s) ? Number(s.replaceAll(".", "")) : NaN;
  return n <= MAX_COST ? n : NaN;
}

// Phiếu đang làm → Xong. onSubmit({ cost, note }) ném lỗi thì hiện ngay trong hộp
export default function CompleteTicketModal({ ticket, onClose, onSubmit }) {
  const [costText, setCostText] = useState("");
  const [note, setNote] = useState("");
  const [error, setError] = useState("");
  const [sending, setSending] = useState(false);

  const cost = parseCost(costText);
  const badCost = Number.isNaN(cost);

  const submit = async () => {
    if (sending || badCost) return;
    setError("");
    setSending(true);
    try {
      await onSubmit({ cost, note: note.trim() || null });
    } catch (err) {
      setError(err.message);
      setSending(false);
    }
  };

  return (
    <Modal
      open
      title={`Xong phiếu ${MAINTENANCE_TYPE[ticket.type]?.label.toLowerCase() ?? ""} ${ticket.itemCode}`}
      onClose={() => !sending && onClose()}
      footer={
        <>
          <button type="button" className="rental-btn" disabled={sending} onClick={onClose}>Đóng</button>
          <button type="button" className="rental-btn rental-btn--primary" disabled={sending || badCost} onClick={submit}>
            {sending ? "Đang lưu..." : "Xong, đưa bộ về Sẵn sàng"}
          </button>
        </>
      }
    >
      <fieldset className="ops-fieldset" disabled={sending}>
        <p>{itemText(ticket)}</p>
        <div className="rental-modal-field">
          <label htmlFor="ticket-cost">Chi phí (đồng, không bắt buộc)</label>
          <input
            id="ticket-cost"
            className="ops-input"
            type="text"
            inputMode="numeric"
            placeholder="50000"
            value={costText}
            aria-invalid={badCost}
            aria-describedby="ticket-cost-hint"
            onChange={(e) => setCostText(e.target.value)}
          />
          <span id="ticket-cost-hint" className={badCost ? "field-error" : "form-hint"} role={badCost ? "alert" : undefined}>
            {badCost
              ? `Chi phí là số nguyên từ 0 đến ${formatVND(MAX_COST)}`
              : cost == null ? "Bỏ trống nếu không ghi chi phí" : `= ${formatVND(cost)}`}
          </span>
        </div>
        <div className="rental-modal-field">
          <label htmlFor="ticket-done-note">Ghi chú (không bắt buộc)</label>
          <textarea id="ticket-done-note" maxLength={500} value={note} onChange={(e) => setNote(e.target.value)} />
        </div>
      </fieldset>
      {error && <div className="form-alert" role="alert">{error}</div>}
    </Modal>
  );
}
