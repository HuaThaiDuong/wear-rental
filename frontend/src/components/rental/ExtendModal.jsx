import { useEffect, useRef, useState } from "react";
import { api } from "../../api/client.js";
import { addDays, diffDays, formatDate } from "../../utils/dates.js";
import { formatVND } from "../../utils/format.js";
import Modal from "../Modal.jsx";
import PaymentFields, { EMPTY_PAYMENT, paymentBody } from "../staff/PaymentFields.jsx";
import "../../styles/extension.css";

function clampEndDate(candidate, minDate, maxDate) {
  if (!candidate || candidate < minDate) return minDate;
  if (candidate > maxDate) return maxDate;
  return candidate;
}

export default function ExtendModal({ open, orderId, mode = "customer", onClose, onDone }) {
  const [options, setOptions] = useState(null);
  const [loading, setLoading] = useState(false);
  const [loadError, setLoadError] = useState("");
  const [newEndDate, setNewEndDate] = useState("");
  const [payment, setPayment] = useState(EMPTY_PAYMENT);
  const [note, setNote] = useState("");
  const [submitError, setSubmitError] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [reloadCount, setReloadCount] = useState(0);

  const openRef = useRef(open);
  openRef.current = open;
  const seqRef = useRef(0);

  const optionsPath =
    mode === "staff" ? `/staff/orders/${orderId}/extension` : `/me/orders/${orderId}/extension`;
  const submitPath =
    mode === "staff" ? `/staff/orders/${orderId}/extensions` : `/me/orders/${orderId}/extensions`;

  useEffect(() => {
    if (!open) return;
    let ignore = false;
    const seq = ++seqRef.current;

    setOptions(null);
    setLoading(true);
    setLoadError("");
    setNewEndDate("");
    setPayment(EMPTY_PAYMENT);
    setNote("");
    setSubmitError("");
    setSubmitting(false);

    api
      .get(optionsPath)
      .then((data) => {
        if (ignore || seq !== seqRef.current) return;
        setOptions(data);
        if (data?.allowed && data.currentEndDate && data.maxEndDate) {
          setNewEndDate(addDays(data.currentEndDate, 1));
        }
      })
      .catch((err) => {
        if (ignore || seq !== seqRef.current) return;
        setLoadError(err?.message || "Không tải được thông tin gia hạn");
      })
      .finally(() => {
        if (ignore || seq !== seqRef.current) return;
        setLoading(false);
      });

    return () => {
      ignore = true;
    };
  }, [open, optionsPath, reloadCount]);

  const refreshOptionsAfterUnavailable = () => {
    const seq = ++seqRef.current;
    api
      .get(optionsPath)
      .then((data) => {
        if (!openRef.current || seq !== seqRef.current) return;
        setOptions(data);
        if (data?.allowed && data.currentEndDate && data.maxEndDate) {
          const minDate = addDays(data.currentEndDate, 1);
          setNewEndDate((prev) => clampEndDate(prev, minDate, data.maxEndDate));
        } else {
          setNewEndDate("");
        }
      })
      .catch(() => {
        // Giữ thông báo EXTENSION_UNAVAILABLE đang hiện
      });
  };

  const minDate = options?.allowed && options.currentEndDate ? addDays(options.currentEndDate, 1) : "";
  const maxDate = options?.allowed ? options.maxEndDate : "";
  const extraDays =
    options?.allowed && options.currentEndDate && newEndDate
      ? diffDays(options.currentEndDate, newEndDate)
      : 0;
  const fee = options?.allowed ? Number(options.feePerDay ?? 0) * extraDays : 0;

  const handleSubmit = async () => {
    if (submitting || !options?.allowed || !newEndDate) return;
    setSubmitError("");
    setSubmitting(true);
    try {
      if (mode === "customer") {
        const res = await api.post(submitPath, { newEndDate });
        window.location.assign(res.payment.checkoutUrl);
        return;
      }
      const updated = await api.post(submitPath, {
        newEndDate,
        payment: {
          ...paymentBody(payment),
          note: note.trim() || null,
        },
      });
      onDone?.(updated);
    } catch (err) {
      setSubmitting(false);
      setSubmitError(err?.message || "Không thể gia hạn đơn");
      if (err?.code === "EXTENSION_UNAVAILABLE") {
        refreshOptionsAfterUnavailable();
      }
    }
  };

  const canSubmit = Boolean(!loading && !loadError && options?.allowed && newEndDate && extraDays > 0);

  return (
    <Modal
      open={open}
      title="Gia hạn thuê"
      onClose={() => !submitting && onClose()}
      footer={
        <>
          <button
            type="button"
            className="rental-btn"
            disabled={submitting}
            onClick={onClose}
          >
            Đóng
          </button>
          {canSubmit && (
            <button
              type="button"
              className="rental-btn rental-btn--primary"
              disabled={submitting}
              onClick={handleSubmit}
            >
              {submitting
                ? mode === "customer"
                  ? "Đang chuyển thanh toán..."
                  : "Đang lưu..."
                : mode === "customer"
                  ? `Thanh toán ${formatVND(fee)}`
                  : `Xác nhận gia hạn (${formatVND(fee)})`}
            </button>
          )}
        </>
      }
    >
      {loading && <p>Đang kiểm tra lịch gia hạn...</p>}

      {!loading && loadError && (
        <div>
          <div className="form-alert" role="alert">
            {loadError}
          </div>
          <div style={{ marginTop: 12 }}>
            <button
              type="button"
              className="rental-btn"
              onClick={() => setReloadCount((c) => c + 1)}
            >
              Thử lại
            </button>
          </div>
        </div>
      )}

      {!loading && !loadError && options && !options.allowed && (
        <div className="form-alert" role="alert">
          {options.reason}
        </div>
      )}

      {!loading && !loadError && options?.allowed && (
        <fieldset className="ext-fieldset" disabled={submitting}>
          <div className="ext-picker">
            <button
              type="button"
              className="rental-btn ext-step-btn"
              aria-label="Giảm 1 ngày"
              disabled={submitting || !minDate || newEndDate <= minDate}
              onClick={() => setNewEndDate((d) => addDays(d, -1))}
            >
              −
            </button>
            <span className="ext-picker__label">
              Trả ngày {formatDate(newEndDate)} (thêm {extraDays} ngày)
            </span>
            <button
              type="button"
              className="rental-btn ext-step-btn"
              aria-label="Tăng 1 ngày"
              disabled={submitting || !maxDate || newEndDate >= maxDate}
              onClick={() => setNewEndDate((d) => addDays(d, 1))}
            >
              +
            </button>
          </div>

          <div className="ext-summary">
            <span className="ext-summary__fee">
              Thêm {extraDays} ngày × {formatVND(options.feePerDay)} = {formatVND(fee)}
            </span>
            {options.limitReason && (
              <span className="ext-summary__limit">{options.limitReason}</span>
            )}
          </div>

          {mode === "staff" && (
            <div className="ops-box">
              <PaymentFields
                id="extend"
                label="Hình thức thanh toán"
                value={payment}
                onChange={setPayment}
              />
              <div className="rental-modal-field">
                <label htmlFor="extend-note-input">Ghi chú (không bắt buộc)</label>
                <textarea
                  id="extend-note-input"
                  className="ext-textarea"
                  maxLength={255}
                  value={note}
                  onChange={(e) => setNote(e.target.value)}
                />
              </div>
            </div>
          )}
        </fieldset>
      )}

      {submitError && (
        <div className="form-alert" role="alert" style={{ marginTop: 12 }}>
          {submitError}
        </div>
      )}
    </Modal>
  );
}
