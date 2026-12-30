import { useEffect, useState } from "react";
import { api } from "../../api/client.js";
import { ITEM_STATUS } from "../../utils/catalog.js";
import { formatVND } from "../../utils/format.js";
import { isStaleOrder } from "../../utils/orders.js";
import Modal from "../Modal.jsx";
import PaymentFields, { EMPTY_PAYMENT, paymentBody } from "./PaymentFields.jsx";
import { SwapPicker, variantText } from "./SwapModal.jsx";

// Giao đồ. order là StaffOrderDetail của trang; đổi bộ ở đây chỉ thay order, các ô đã nhập vẫn giữ nguyên.
// onSwapped, onDone nhận StaffOrderDetail mới; onRefresh tải lại đơn mà không đóng hộp
export default function PickupModal({ order, onClose, onSwapped, onDone, onStale, onRefresh }) {
  const [identityChecked, setIdentityChecked] = useState(false);
  const [payment, setPayment] = useState(EMPTY_PAYMENT);
  const [note, setNote] = useState("");
  const [swapLineId, setSwapLineId] = useState(null);
  const [error, setError] = useState("");
  const [sending, setSending] = useState(false);

  // Trạng thái bộ có thể đã đổi từ lúc mở trang (vừa giặt xong, vừa đưa đi sửa)
  useEffect(() => { onRefresh(); }, []);

  const notReady = order.items.filter((i) => !i.itemReady);
  const mustPay = order.paymentRequiredAtPickup;

  const submit = async () => {
    if (sending) return;
    if (!identityChecked) {
      setError("Vui lòng kiểm tra giấy tờ của khách");
      return;
    }
    setError("");
    setSending(true);
    try {
      onDone(await api.post(`/staff/orders/${order.id}/pickup`, {
        identityChecked: true,
        payment: mustPay ? paymentBody(payment) : null,
        note: note.trim() || null,
      }));
    } catch (err) {
      if (isStaleOrder(err)) {
        onStale(err.message);
        return;
      }
      setError(err.message);
      setSending(false);
      onRefresh(); // ITEM_NOT_READY: hiện đúng bộ phải đổi
    }
  };

  return (
    <Modal
      open
      title={`Giao đồ ${order.code}`}
      onClose={() => !sending && onClose()}
      footer={
        <>
          <button type="button" className="rental-btn" disabled={sending} onClick={onClose}>Đóng</button>
          <button
            type="button"
            className="rental-btn rental-btn--primary"
            disabled={sending || notReady.length > 0}
            onClick={submit}
          >
            {sending ? "Đang giao..." : mustPay ? `Thu ${formatVND(order.totalAmount)} và giao đồ` : "Giao đồ"}
          </button>
        </>
      }
    >
      <fieldset className="ops-fieldset" disabled={sending}>
        {notReady.length > 0 && (
          <div className="ops-warning" role="status">
            {notReady.length} bộ chưa sẵn sàng. Đổi sang bộ khác trước khi giao.
          </div>
        )}
        <ul className="ops-lines">
          {order.items.map((line) => (
            <li key={line.id}>
              <div className="ops-line__head">
                <span className="ops-line__text">
                  <b>{line.itemCode}</b>
                  <small>{variantText(line)}</small>
                </span>
                <span className={`status-badge status-badge--${line.itemReady ? "success" : "danger"}`}>
                  {ITEM_STATUS[line.itemStatus] ?? line.itemStatus}
                </span>
                {!line.itemReady && line.canSwap && swapLineId !== line.id && (
                  <button type="button" className="rental-btn" onClick={() => setSwapLineId(line.id)}>Đổi bộ</button>
                )}
              </div>
              {swapLineId === line.id && (
                <SwapPicker
                  orderId={order.id}
                  line={line}
                  onCancel={() => setSwapLineId(null)}
                  onStale={onStale}
                  onSwapped={(updated) => {
                    setSwapLineId(null);
                    setError("");
                    onSwapped(updated);
                  }}
                />
              )}
            </li>
          ))}
        </ul>

        {mustPay && (
          <div className="ops-box">
            <p>Đơn trả khi nhận đồ. Số tiền phải thu: <strong>{formatVND(order.totalAmount)}</strong></p>
            <PaymentFields id="pickup" value={payment} onChange={setPayment} />
          </div>
        )}

        <label className="ops-check">
          <input
            type="checkbox"
            checked={identityChecked}
            onChange={(e) => {
              setIdentityChecked(e.target.checked);
              setError("");
            }}
          />
          Đã kiểm tra giấy tờ
        </label>

        <div className="rental-modal-field">
          <label htmlFor="pickup-note">Ghi chú (không bắt buộc)</label>
          <textarea id="pickup-note" maxLength={500} value={note} onChange={(e) => setNote(e.target.value)} />
        </div>
      </fieldset>
      {error && <div className="form-alert" role="alert">{error}</div>}
    </Modal>
  );
}
