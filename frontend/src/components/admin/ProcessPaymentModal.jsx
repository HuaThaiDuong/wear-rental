import { useEffect, useState } from "react";
import { api } from "../../api/client.js";
import Modal from "../Modal.jsx";
import PaymentFields, { EMPTY_PAYMENT, paymentBody } from "../staff/PaymentFields.jsx";
import { formatVND } from "../../utils/format.js";
import "../../styles/my-rentals.css";

// Modal xử lý khoản thanh toán đang chờ (tiền mặt hoặc chuyển khoản)
export default function ProcessPaymentModal({ open, payment, onClose, onDone }) {
  const [payFields, setPayFields] = useState(EMPTY_PAYMENT);
  const [note, setNote] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    if (!open || !payment) return;
    setPayFields({
      method: payment.method === "BANK_TRANSFER" ? "BANK_TRANSFER" : "CASH",
      reference: payment.reference ?? "",
    });
    setNote(payment.note ?? "");
    setError("");
  }, [open, payment]);

  function handleClose() {
    if (!submitting) onClose();
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (!payment) return;
    const body = paymentBody(payFields);
    if (body.method === "BANK_TRANSFER" && !body.reference) {
      setError("Vui lòng nhập mã giao dịch khi chuyển khoản");
      return;
    }

    setSubmitting(true);
    setError("");
    try {
      const updated = await api.post(`/admin/payments/${payment.id}/process`, {
        ...body,
        note: note.trim() || null,
      });
      onDone(updated);
    } catch (err) {
      setError(err.message || "Không thể xử lý khoản thanh toán");
    } finally {
      setSubmitting(false);
    }
  }

  const confirmText = payment
    ? payment.type === "REFUND"
      ? `Đã hoàn ${formatVND(payment.amount)} cho khách`
      : `Đã thu ${formatVND(payment.amount)} của khách`
    : "";

  return (
    <Modal
      open={open}
      title="Xử lý thanh toán"
      onClose={handleClose}
      footer={
        <>
          <button type="button" className="rental-btn" onClick={handleClose} disabled={submitting}>
            Hủy
          </button>
          <button
            type="submit"
            form="process-payment-form"
            className="rental-btn rental-btn--primary"
            disabled={submitting}
          >
            {submitting ? "Đang xử lý..." : "Xác nhận"}
          </button>
        </>
      }
    >
      <form id="process-payment-form" className="pay-modal-form" onSubmit={handleSubmit}>
        <p className="pay-modal-confirm">{confirmText}</p>
        <PaymentFields
          id="admin-pay"
          value={payFields}
          onChange={(next) => {
            setPayFields(next);
            setError("");
          }}
        />
        <div className="rental-modal-field">
          <label htmlFor="admin-pay-note">Ghi chú (tùy chọn)</label>
          <textarea
            id="admin-pay-note"
            className="pay-modal-note"
            rows={2}
            maxLength={255}
            value={note}
            onChange={(e) => setNote(e.target.value)}
          />
        </div>
        {error && <p className="pay-modal-err">{error}</p>}
      </form>
    </Modal>
  );
}
