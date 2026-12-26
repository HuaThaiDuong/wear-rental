import { useEffect, useRef, useState } from "react";
import { api } from "../../api/client.js";
import { ITEM_STATUS, SIZES } from "../../utils/catalog.js";
import { formatDate, todayVN } from "../../utils/dates.js";
import { MAINTENANCE_TYPE } from "../../utils/orders.js";
import { toQuery } from "../../utils/query.js";
import Modal from "../Modal.jsx";

const LIMIT = 20;
const BLOCKED = {
  RENTED: "Khách đang thuê, không mở phiếu được",
  RETIRED: "Đã ngừng dùng, không mở phiếu được",
};

// "M · Đen"; size, màu có thể null. Dùng chung với các trang Bảo trì và Lịch tồn kho
export const sizeColor = ({ size, color }) =>
  [SIZES.find((s) => s.value === size)?.label ?? size, color].filter(Boolean).join(" · ");

export const itemText = (item) => [item.productName, sizeColor(item)].filter(Boolean).join(" · ");

// Gõ mã tem hoặc tên → các bộ khớp. Bộ không mở phiếu được vẫn hiện, kèm lý do
function ItemPicker({ onPick }) {
  const [q, setQ] = useState("");
  const [found, setFound] = useState(null); // null: chưa có kết quả của từ khóa hiện tại
  const [retryKey, setRetryKey] = useState(0);
  const term = q.trim();

  useEffect(() => {
    setFound(null);
    if (!term) return undefined;
    let ignore = false;
    const timer = setTimeout(() => {
      api.get("/staff/items" + toQuery({ q: term, limit: LIMIT }))
        .then((data) => { if (!ignore) setFound(data); })
        .catch((err) => { if (!ignore) setFound({ error: err.message }); });
    }, 300);
    return () => {
      ignore = true;
      clearTimeout(timer);
    };
  }, [term, retryKey]);

  return (
    <div className="rental-modal-field">
      <label htmlFor="ticket-item">Bộ đồ</label>
      <input
        id="ticket-item"
        className="ops-input"
        type="search"
        autoComplete="off"
        placeholder="Gõ mã tem hoặc tên sản phẩm"
        maxLength={100}
        value={q}
        onChange={(e) => setQ(e.target.value)}
      />
      <div role="status">
        {term && !found && <span className="form-hint">Đang tìm...</span>}
        {found?.items?.length === 0 && <span className="form-hint">Không có bộ đồ phù hợp</span>}
        {found?.totalItems > LIMIT && (
          <span className="form-hint">Mới hiện {LIMIT}/{found.totalItems} bộ, gõ thêm để thu hẹp</span>
        )}
      </div>
      {found?.error && (
        <div className="form-alert" role="alert">
          {found.error}{" "}
          <button type="button" className="flow-link" onClick={() => setRetryKey((k) => k + 1)}>Thử lại</button>
        </div>
      )}
      {found?.items?.length > 0 && (
        <ul className="mt-options" aria-label="Bộ đồ khớp từ khóa">
          {found.items.map((item) => (
            <li key={item.id}>
              <button type="button" disabled={Boolean(BLOCKED[item.status])} onClick={() => onPick(item)}>
                <b>{item.code}</b>
                <span>{itemText(item)}</span>
                <small>{BLOCKED[item.status] ?? ITEM_STATUS[item.status] ?? item.status}</small>
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

// Mở phiếu giặt/sửa cho một bộ. onSubmit({ itemId, type, note, dueDate }) ném lỗi thì hiện ngay trong hộp
export default function CreateTicketModal({ onClose, onSubmit }) {
  const [item, setItem] = useState(null); // InventoryItemRow đã chọn
  const [type, setType] = useState("CLEANING");
  const [dueDate, setDueDate] = useState("");
  const [note, setNote] = useState("");
  const [error, setError] = useState("");
  const [sending, setSending] = useState(false);
  const dueRef = useRef(null);

  const submit = async () => {
    if (sending || !item) return;
    // Gõ dở ngày thì value vẫn là "": không được coi như bỏ trống
    if (!dueRef.current.validity.valid) {
      setError("Hạn phải là một ngày đầy đủ, từ hôm nay trở đi. Không cần hạn thì xóa trống ô này");
      return;
    }
    setError("");
    setSending(true);
    try {
      await onSubmit({ itemId: item.id, type, note: note.trim() || null, dueDate: dueDate || null });
    } catch (err) {
      setError(err.message);
      setSending(false);
    }
  };

  return (
    <Modal
      open
      title="Tạo phiếu bảo trì"
      onClose={() => !sending && onClose()}
      footer={
        <>
          <button type="button" className="rental-btn" disabled={sending} onClick={onClose}>Đóng</button>
          <button type="button" className="rental-btn rental-btn--primary" disabled={sending || !item} onClick={submit}>
            {sending ? "Đang tạo..." : `Tạo phiếu ${MAINTENANCE_TYPE[type].label.toLowerCase()}`}
          </button>
        </>
      }
    >
      <fieldset className="ops-fieldset" disabled={sending}>
        {item ? (
          <div className="ops-box">
            <div className="ops-line__head">
              <span className="ops-line__text">
                <b>{item.code}</b>
                <small>{itemText(item)}</small>
                <small>
                  {ITEM_STATUS[item.status] ?? item.status}
                  {item.booking
                    ? `, đơn kế tiếp ${item.booking.orderCode} nhận ${formatDate(item.booking.startDate)}`
                    : ", chưa có đơn sắp tới"}
                  {item.upcomingCount > 1 && ` và ${item.upcomingCount - 1} đơn khác`}
                </small>
              </span>
              <button type="button" className="rental-btn" onClick={() => { setItem(null); setError(""); }}>Chọn bộ khác</button>
            </div>
          </div>
        ) : (
          <ItemPicker onPick={(picked) => { setItem(picked); setError(""); }} />
        )}

        <div className="rental-modal-field" role="radiogroup" aria-label="Loại phiếu">
          <span>Loại phiếu</span>
          <div className="ops-radios">
            {Object.entries(MAINTENANCE_TYPE).map(([value, { label }]) => (
              <label key={value}>
                <input type="radio" name="ticket-type" checked={type === value} onChange={() => setType(value)} />
                {label}
              </label>
            ))}
          </div>
        </div>

        {type === "REPAIR" && (
          <div className="ops-warning" role="status">
            Tạo phiếu sửa sẽ tự đổi các đơn sắp tới đang giữ bộ này sang bộ khác cùng loại. Đơn nào không còn bộ để đổi
            sẽ hiện trong báo cáo sau khi tạo.
          </div>
        )}

        <div className="rental-modal-field">
          <label htmlFor="ticket-due">Cần xong trước (không bắt buộc)</label>
          <input
            id="ticket-due"
            className="ops-input"
            type="date"
            min={todayVN()}
            ref={dueRef}
            value={dueDate}
            aria-describedby="ticket-due-hint"
            onChange={(e) => setDueDate(e.target.value)}
          />
          <span id="ticket-due-hint" className="form-hint">Bỏ trống thì hệ thống tự lấy ngày nhận của đơn kế tiếp</span>
        </div>

        <div className="rental-modal-field">
          <label htmlFor="ticket-note">Ghi chú (không bắt buộc)</label>
          <textarea id="ticket-note" maxLength={500} value={note} onChange={(e) => setNote(e.target.value)} />
        </div>
      </fieldset>
      {error && <div className="form-alert" role="alert">{error}</div>}
    </Modal>
  );
}
