import { useEffect, useState } from "react";
import { api } from "../../api/client.js";
import { ITEM_STATUS } from "../../utils/catalog.js";
import { formatVND } from "../../utils/format.js";
import { RETURN_CONDITION, isStaleOrder } from "../../utils/orders.js";
import Modal from "../Modal.jsx";
import PaymentFields, { EMPTY_PAYMENT, paymentBody } from "./PaymentFields.jsx";
import { variantText } from "./SwapModal.jsx";

const MIN_DAMAGE_FEE = 1000; // cùng số với backend (ReturnCalculator)
const NEW_PICK = { condition: "GOOD", fee: "", note: "" };

// max: mức tối đa của dòng, undefined khi preview chưa trả về. 0: chính sách không cho thu, backend tính phí 0
const needsFee = (pick, max) => pick.condition === "DAMAGED" && max !== 0;
const feeOutOfRange = (pick, max) =>
  needsFee(pick, max) && max != null && pick.fee !== "" && (Number(pick.fee) < MIN_DAMAGE_FEE || Number(pick.fee) > max);

// Bấm nút là ghi nhận tiền nên chữ trên nút nói rõ kết quả
function confirmLabel(result, settling) {
  if (!result) return "Xác nhận trả đồ";
  if (!result.completesOrder) return `Xác nhận trả ${result.lines.length} bộ, chưa hoàn cọc`;
  const { depositRefund, extraCharge } = result.settlement;
  const now = settling ? " ngay" : "";
  if (extraCharge > 0) return `Xác nhận trả, thu thêm${now} ${formatVND(extraCharge)}`;
  if (depositRefund > 0) return `Xác nhận trả, hoàn cọc${now} ${formatVND(depositRefund)}`;
  return "Xác nhận trả, không hoàn cọc";
}

// Nhận trả đồ, từng phần hoặc hết đơn. onDone nhận StaffOrderDetail mới
export default function ReturnModal({ order, onClose, onDone, onStale }) {
  const lines = order.items.filter((i) => !i.returnedAt);
  // lineId → { condition, fee, note }; không có = bộ này chưa trả. Nhiều bộ thì để nhân viên tự tích theo đồ thật nhận được
  const [picks, setPicks] = useState(() => (lines.length === 1 ? { [lines[0].id]: NEW_PICK } : {}));
  const [maxFees, setMaxFees] = useState({}); // lineId → phí hư hỏng tối đa, lấy từ preview
  const [preview, setPreview] = useState(null); // { key, result } hoặc { key, error }
  const [retry, setRetry] = useState(0);
  const [note, setNote] = useState("");
  const [settling, setSettling] = useState(false);
  const [payment, setPayment] = useState(EMPTY_PAYMENT);
  const [error, setError] = useState("");
  const [sending, setSending] = useState(false);

  const picked = lines.filter((l) => picks[l.id]);
  // Chưa biết mức tối đa thì chưa gửi phí: lần preview đầu chỉ để lấy mức đó
  const items = picked.map(({ id }) => {
    const { condition, fee } = picks[id];
    const send = needsFee(picks[id], maxFees[id]) && maxFees[id] != null && fee !== "";
    return { lineId: id, condition, damageFee: send ? Number(fee) : null };
  });
  const invalidFee = picked.some((l) => feeOutOfRange(picks[l.id], maxFees[l.id]));
  const missingFee = picked.some((l) => needsFee(picks[l.id], maxFees[l.id]) && picks[l.id].fee === "");

  // key = đúng những gì ảnh hưởng tới số tiền. Kết quả chỉ được dùng khi key của nó khớp lựa chọn hiện tại
  const key = items.length > 0 && !invalidFee ? JSON.stringify(items) : null;
  const current = key && preview?.key === key ? preview : null;
  const result = current?.result ?? null;

  useEffect(() => {
    if (!key) return;
    let cancelled = false;
    const timer = setTimeout(() => {
      api.post(`/staff/orders/${order.id}/return/preview`, { items: JSON.parse(key) })
        .then((data) => {
          if (cancelled) return;
          setMaxFees((prev) => ({ ...prev, ...data.maxDamageFee }));
          setPreview({ key, result: data });
        })
        .catch((err) => {
          if (cancelled) return;
          if (isStaleOrder(err)) onStale(err.message);
          else setPreview({ key, error: err.message });
        });
    }, 300);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [key, retry, order.id]);

  const update = (id, patch) => {
    setError("");
    setPicks((prev) => ({ ...prev, [id]: { ...prev[id], ...patch } }));
  };
  const toggle = (id) => {
    setError("");
    setPicks((prev) => {
      const { [id]: old, ...rest } = prev;
      return old ? rest : { ...prev, [id]: NEW_PICK };
    });
  };

  const settlement = result?.settlement;
  const canSettle = Boolean(settlement && (settlement.depositRefund > 0 || settlement.extraCharge > 0));
  const canConfirm = Boolean(result) && !missingFee && !sending;

  const submit = async () => {
    if (!canConfirm) return;
    setError("");
    setSending(true);
    try {
      onDone(await api.post(`/staff/orders/${order.id}/return`, {
        items: items.map((i) => ({
          ...i,
          note: i.condition === "GOOD" ? null : picks[i.lineId].note.trim() || null,
        })),
        note: note.trim() || null,
        settleNow: canSettle && settling ? paymentBody(payment) : null,
      }));
    } catch (err) {
      if (isStaleOrder(err)) {
        onStale(err.message);
        return;
      }
      setError(err.message);
      setSending(false);
    }
  };

  return (
    <Modal
      open
      title={`Nhận trả đồ ${order.code}`}
      onClose={() => !sending && onClose()}
      footer={
        <>
          <button type="button" className="rental-btn" disabled={sending} onClick={onClose}>Đóng</button>
          <button type="button" className="rental-btn rental-btn--primary" disabled={!canConfirm} onClick={submit}>
            {sending ? "Đang lưu..." : confirmLabel(result, canSettle && settling)}
          </button>
        </>
      }
    >
      <fieldset className="ops-fieldset ops-return" disabled={sending}>
        <p>Tích những bộ khách trả lần này rồi chọn tình trạng từng bộ.</p>
        <ul className="ops-lines">
          {lines.map((line) => {
            const pick = picks[line.id];
            const max = maxFees[line.id];
            const fees = result?.lines.find((l) => l.lineId === line.id);
            const badFee = pick && feeOutOfRange(pick, max);
            return (
              <li key={line.id}>
                <label className="ops-line__head">
                  <input type="checkbox" checked={Boolean(pick)} onChange={() => toggle(line.id)} />
                  <span className="ops-line__text">
                    <b>{line.itemCode}</b>
                    <small>{variantText(line)}</small>
                  </span>
                </label>
                {pick && (
                  <div className="ops-line__form">
                    <div className="rental-modal-field">
                      <label htmlFor={`condition-${line.id}`}>Tình trạng</label>
                      <select
                        id={`condition-${line.id}`}
                        className="ops-input"
                        value={pick.condition}
                        onChange={(e) => update(line.id, { condition: e.target.value })}
                      >
                        {Object.entries(RETURN_CONDITION).map(([value, { label }]) => (
                          <option key={value} value={value}>{label}</option>
                        ))}
                      </select>
                    </div>
                    {needsFee(pick, max) && (
                      <div className="rental-modal-field">
                        <label htmlFor={`fee-${line.id}`}>Phí hư hỏng (đ)</label>
                        <input
                          id={`fee-${line.id}`}
                          className="ops-input"
                          type="text"
                          inputMode="numeric"
                          autoComplete="off"
                          value={pick.fee && Number(pick.fee).toLocaleString("vi-VN")}
                          onChange={(e) => update(line.id, { fee: e.target.value.replace(/\D/g, "").slice(0, 10) })}
                          aria-invalid={Boolean(badFee)}
                          aria-describedby={`fee-hint-${line.id}`}
                        />
                        <span id={`fee-hint-${line.id}`} className={badFee ? "field-error" : "form-hint"} role={badFee ? "alert" : undefined}>
                          {max == null
                            ? "Đang lấy mức tối đa..."
                            : badFee
                              ? `Phí hư hỏng từ ${formatVND(MIN_DAMAGE_FEE)} đến ${formatVND(max)}`
                              : `Tối đa ${formatVND(max)}`}
                        </span>
                      </div>
                    )}
                    {pick.condition !== "GOOD" && (
                      <div className="rental-modal-field ops-line__note">
                        <label htmlFor={`note-${line.id}`}>Ghi chú kiểm tra (khách xem được)</label>
                        <input
                          id={`note-${line.id}`}
                          className="ops-input"
                          type="text"
                          maxLength={500}
                          value={pick.note}
                          onChange={(e) => update(line.id, { note: e.target.value })}
                        />
                      </div>
                    )}
                    {fees && (
                      <small className="ops-line__fees">
                        {fees.lateDays > 0 && `Trễ ${fees.lateDays} ngày: ${formatVND(fees.lateFee)} · `}
                        {fees.damageFee > 0 &&
                          `${fees.condition === "LOST" ? "Đền mất đồ" : "Hư hỏng"}: ${formatVND(fees.damageFee)} · `}
                        Bộ chuyển sang “{ITEM_STATUS[fees.itemStatusAfter] ?? fees.itemStatusAfter}”
                      </small>
                    )}
                  </div>
                )}
              </li>
            );
          })}
        </ul>

        <div className="ops-box" aria-live="polite">
          {items.length === 0 ? (
            <p>Chọn ít nhất 1 bộ để trả</p>
          ) : invalidFee ? (
            <p>Sửa lại phí hư hỏng để xem số tiền</p>
          ) : current?.error ? (
            <>
              <p className="field-error">{current.error}</p>
              <button type="button" className="rental-btn" onClick={() => { setPreview(null); setRetry((n) => n + 1); }}>
                Tính lại
              </button>
            </>
          ) : !result ? (
            <p>Đang tính phí...</p>
          ) : (
            <>
              <dl className="ops-money">
                <dt>Phí trễ</dt>
                <dd>{formatVND(result.feesSoFar.lateFee)}</dd>
                <dt>Phí hư hỏng, mất đồ</dt>
                <dd>{formatVND(result.feesSoFar.damageFee)}</dd>
                {settlement && (
                  <>
                    <dt>Tiền cọc</dt>
                    <dd>{formatVND(settlement.deposit)}</dd>
                    <dt className="ops-money__total">{settlement.extraCharge > 0 ? "Thu thêm của khách" : "Hoàn cọc cho khách"}</dt>
                    <dd className="ops-money__total">
                      {formatVND(settlement.extraCharge > 0 ? settlement.extraCharge : settlement.depositRefund)}
                    </dd>
                  </>
                )}
              </dl>
              {missingFee && <p className="field-error">Chưa nhập phí hư hỏng nên số trên chưa đủ</p>}
              {!settlement && (
                <small>Đơn còn bộ chưa trả: cọc được quyết toán khi trả bộ cuối cùng. Phí trên gồm cả các lần trả trước.</small>
              )}
            </>
          )}
        </div>

        {canSettle && (
          <>
            <label className="ops-check">
              <input type="checkbox" checked={settling} onChange={(e) => setSettling(e.target.checked)} />
              {settlement.extraCharge > 0 ? "Thu thêm ngay tại quầy" : "Hoàn cọc ngay tại quầy"}
            </label>
            {settling ? (
              <PaymentFields id="settle" label="Hình thức" value={payment} onChange={setPayment} />
            ) : (
              <small>Không tích: khoản này chờ quản trị xử lý ở trang Thanh toán.</small>
            )}
          </>
        )}

        <div className="rental-modal-field">
          <label htmlFor="return-note">Ghi chú lần trả (không bắt buộc)</label>
          <textarea id="return-note" maxLength={500} value={note} onChange={(e) => setNote(e.target.value)} />
        </div>
      </fieldset>
      {error && <div className="form-alert" role="alert">{error}</div>}
    </Modal>
  );
}
