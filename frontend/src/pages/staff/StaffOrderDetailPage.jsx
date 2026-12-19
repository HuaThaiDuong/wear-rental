import { useCallback, useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { api } from "../../api/client.js";
import Modal from "../../components/Modal.jsx";
import OrderStatusBadge from "../../components/OrderStatusBadge.jsx";
import { ITEM_STATUS } from "../../utils/catalog.js";
import { formatDate } from "../../utils/dates.js";
import { formatDateTime, formatVND } from "../../utils/format.js";
import {
  ORDER_CHANNEL,
  PAYMENT_METHOD,
  PAYMENT_STATUS,
  PAYMENT_TYPE,
  isAwaitingPickupPayment,
} from "../../utils/orders.js";
import "../../styles/forms.css";
import "../../styles/my-rentals.css";
import "../../styles/staff-orders.css";

const CANCELLED_BY_STAFF_VIEW = {
  CUSTOMER: "Khách",
  STAFF: "Nhân viên",
  SYSTEM: "Hệ thống",
};

export default function StaffOrderDetailPage() {
  const { id } = useParams();

  const [detail, setDetail] = useState(null);
  const [loading, setLoading] = useState(true);
  const [notFound, setNotFound] = useState(false);
  const [loadError, setLoadError] = useState("");
  const [info, setInfo] = useState("");

  // Modal xác nhận thu tiền
  const [payOpen, setPayOpen] = useState(false);
  const [payMethod, setPayMethod] = useState("CASH");
  const [payRef, setPayRef] = useState("");
  const [payNote, setPayNote] = useState("");
  const [payFieldErrors, setPayFieldErrors] = useState({});
  const [payError, setPayError] = useState("");
  const [paySubmitting, setPaySubmitting] = useState(false);

  // Modal hủy đơn
  const [cancelOpen, setCancelOpen] = useState(false);
  const [cancelReason, setCancelReason] = useState("");
  const [cancelReasonError, setCancelReasonError] = useState("");
  const [cancelError, setCancelError] = useState("");
  const [cancelSubmitting, setCancelSubmitting] = useState(false);

  const loadDetail = useCallback(async () => {
    setLoading(true);
    setNotFound(false);
    setLoadError("");
    try {
      const data = await api.get(`/staff/orders/${id}`);
      setDetail(data);
    } catch (err) {
      if (err?.status === 404 || err?.code === "NOT_FOUND") {
        setNotFound(true);
      } else {
        setLoadError(err?.message || "Không tải được chi tiết đơn thuê");
      }
    } finally {
      setLoading(false);
    }
  }, [id]);

  useEffect(() => {
    loadDetail();
  }, [loadDetail]);

  const openPayModal = () => {
    setPayMethod("CASH");
    setPayRef("");
    setPayNote("");
    setPayFieldErrors({});
    setPayError("");
    setPayOpen(true);
  };

  const handleConfirmPayment = async () => {
    if (paySubmitting) return;
    const ref = payRef.trim();
    const note = payNote.trim();
    const nextErrors = {};
    if (ref.length > 100) nextErrors.reference = "Mã giao dịch tối đa 100 ký tự";
    if (note.length > 255) nextErrors.note = "Ghi chú tối đa 255 ký tự";
    setPayFieldErrors(nextErrors);
    if (Object.keys(nextErrors).length > 0) return;

    setPayError("");
    setPaySubmitting(true);
    try {
      const updated = await api.post(`/staff/orders/${id}/confirm-payment`, {
        method: payMethod,
        reference: ref || undefined,
        note: note || undefined,
      });
      setDetail(updated);
      setPayOpen(false);
      setInfo("Đã xác nhận thu tiền");
    } catch (err) {
      setPayError(err?.message || "Không thể xác nhận thu tiền");
    } finally {
      setPaySubmitting(false);
    }
  };

  const openCancelModal = () => {
    setCancelReason("");
    setCancelReasonError("");
    setCancelError("");
    setCancelOpen(true);
  };

  const handleConfirmCancel = async () => {
    if (cancelSubmitting) return;
    const reason = cancelReason.trim();
    if (reason.length < 3 || reason.length > 255) {
      setCancelReasonError("Vui lòng ghi lý do hủy (3–255 ký tự)");
      return;
    }

    setCancelReasonError("");
    setCancelError("");
    setCancelSubmitting(true);
    try {
      const updated = await api.post(`/staff/orders/${id}/cancel`, { reason });
      setDetail(updated);
      setCancelOpen(false);
      setInfo("Đã hủy đơn");
    } catch (err) {
      setCancelError(err?.message || "Không thể hủy đơn");
    } finally {
      setCancelSubmitting(false);
    }
  };

  if (loading) {
    return (
      <div className="state">
        <b>Đang tải...</b>
      </div>
    );
  }

  if (notFound) {
    return (
      <div className="state">
        <b>Không tìm thấy đơn thuê</b>
        <p>
          <Link className="btn" to="/staff/orders">
            Về danh sách đơn
          </Link>
        </p>
      </div>
    );
  }

  if (loadError) {
    return (
      <div className="so-page">
        <div className="form-alert" role="alert">
          {loadError}
        </div>
        <div>
          <button type="button" className="btn" onClick={loadDetail}>
            Thử lại
          </button>
        </div>
      </div>
    );
  }

  if (!detail) return null;

  const paidTotal = (detail.payments ?? [])
    .filter((p) => p.type === "CHARGE" && p.status === "PAID")
    .reduce((sum, p) => sum + Number(p.amount ?? 0), 0);

  return (
    <div className="so-page">
      <Link className="so-back" to="/staff/orders">
        ← Đơn thuê
      </Link>

      {info && (
        <div className="form-info" role="status">
          {info}
        </div>
      )}

      <div className="so-head">
        <div>
          <div className="so-head__title">
            <h1>{detail.code}</h1>
            <OrderStatusBadge status={detail.status} awaitingPickup={isAwaitingPickupPayment(detail)} />
            <span className="pill p-mute">
              {ORDER_CHANNEL[detail.channel]?.label ?? detail.channel}
            </span>
          </div>
          <p className="so-head__sub">Tạo lúc {formatDateTime(detail.createdAt)}</p>
        </div>

        {(detail.canConfirmPayment || detail.canCancel) && (
          <div className="so-head__actions">
            {detail.canConfirmPayment && (
              <button type="button" className="btn pri" onClick={openPayModal}>
                Xác nhận đã thu tiền
              </button>
            )}
            {detail.canCancel && (
              <button type="button" className="btn" onClick={openCancelModal}>
                Hủy đơn
              </button>
            )}
          </div>
        )}
      </div>

      {detail.status === "PENDING_PAYMENT" && (
        <div className="so-banner so-banner--warning">
          <p>Chờ thanh toán, giữ đồ đến {formatDateTime(detail.holdExpiresAt)}</p>
        </div>
      )}

      {detail.status === "EXPIRED" && (
        <div className="so-banner so-banner--neutral">
          <p>Hết hạn thanh toán lúc {formatDateTime(detail.holdExpiresAt)}</p>
        </div>
      )}

      {detail.status === "CANCELLED" && (
        <div className="so-banner so-banner--danger">
          <p>
            Đã hủy lúc {formatDateTime(detail.cancelledAt)} bởi{" "}
            {CANCELLED_BY_STAFF_VIEW[detail.cancelledBy] ?? detail.cancelledBy}
          </p>
          {detail.cancelReason && <p>Lý do: {detail.cancelReason}</p>}
          {detail.cancelFee != null && <p>Phí hủy: {formatVND(detail.cancelFee)}</p>}
          {detail.refundAmount != null && <p>Số tiền hoàn: {formatVND(detail.refundAmount)}</p>}
        </div>
      )}

      <div className="so-grid">
        <section className="card">
          <div className="cardh">
            <h2>Khách hàng</h2>
          </div>
          <div className="card__body so-info-list">
            <p>
              <strong>{detail.customerName}</strong>
            </p>
            <p>
              SĐT:{" "}
              <a href={`tel:${detail.customerPhone}`}>{detail.customerPhone}</a>
            </p>
            {detail.customerEmail && <p>Email: {detail.customerEmail}</p>}
            <p>{detail.userId != null ? `Tài khoản #${detail.userId}` : "Khách tại quầy"}</p>
            {detail.note && <p>Ghi chú: {detail.note}</p>}
          </div>
        </section>

        <section className="card">
          <div className="cardh">
            <h2>Đơn thuê</h2>
          </div>
          <div className="card__body so-info-list">
            <p>
              <strong>
                Nhận {formatDate(detail.startDate)} – Trả {formatDate(detail.endDate)} ·{" "}
                {detail.rentalDays} ngày
              </strong>
            </p>
            {detail.store && (
              <p>
                Cửa hàng: <strong>{detail.store.name}</strong>
                {detail.store.address ? ` (${detail.store.address})` : ""}
              </p>
            )}
            {detail.paidAt && <p>Đã thanh toán lúc {formatDateTime(detail.paidAt)}</p>}
          </div>
        </section>
      </div>

      <section className="card">
        <div className="cardh">
          <h2>Bộ đồ ({detail.items?.length ?? 0})</h2>
        </div>
        <div className="card__body">
          <div className="so-table-wrap">
            <table className="t">
              <thead>
                <tr>
                  <th>Sản phẩm</th>
                  <th>Size</th>
                  <th>Màu</th>
                  <th>Mã tem</th>
                  <th>Trạng thái bộ</th>
                  <th>Lịch</th>
                  <th className="r">Giá/ngày</th>
                  <th className="r">Tiền thuê</th>
                </tr>
              </thead>
              <tbody>
                {(detail.items ?? []).map((item) => (
                  <tr key={item.id}>
                    <td>
                      <div className="so-item-cell">
                        {item.thumbnailUrl ? (
                          <img
                            className="so-thumb"
                            src={item.thumbnailUrl}
                            alt={item.productName}
                          />
                        ) : (
                          <div className="so-thumb so-thumb--empty">—</div>
                        )}
                        <Link to={`/staff/products/${item.productId}/edit`}>
                          {item.productName}
                        </Link>
                      </div>
                    </td>
                    <td>{item.size}</td>
                    <td>{item.color || "—"}</td>
                    <td>
                      <Link to={`/staff/inventory?q=${encodeURIComponent(item.itemCode)}`}>
                        {item.itemCode}
                      </Link>
                    </td>
                    <td>{ITEM_STATUS[item.itemStatus] ?? item.itemStatus}</td>
                    <td>{item.active ? "Đang giữ" : "Đã nhả"}</td>
                    <td className="r num">{formatVND(item.pricePerDay)}</td>
                    <td className="r num">{formatVND(item.rentalFee)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <div className="so-money">
            <div className="so-money__row">
              <span>Tiền thuê</span>
              <span>{formatVND(detail.rentalFee)}</span>
            </div>
            <div className="so-money__row">
              <span>Tiền cọc</span>
              <span>{formatVND(detail.depositAmount)}</span>
            </div>
            <div className="so-money__row so-money__row--total">
              <span>Tổng</span>
              <span>{formatVND(detail.totalAmount)}</span>
            </div>
          </div>
        </div>
      </section>

      <section className="card">
        <div className="cardh">
          <h2>Thanh toán</h2>
        </div>
        <div className="card__body">
          {!detail.payments || detail.payments.length === 0 ? (
            <p className="so-head__sub" style={{ margin: 0 }}>
              Chưa có giao dịch
            </p>
          ) : (
            <div className="so-table-wrap">
              <table className="t">
                <thead>
                  <tr>
                    <th>Thời điểm</th>
                    <th>Loại</th>
                    <th>Hình thức</th>
                    <th className="r">Số tiền</th>
                    <th>Trạng thái</th>
                    <th>Mã GD</th>
                    <th>Ghi chú</th>
                    <th>Người ghi</th>
                  </tr>
                </thead>
                <tbody>
                  {detail.payments.map((p) => {
                    const pStatus = PAYMENT_STATUS[p.status] ?? {
                      label: p.status,
                      tone: "neutral",
                    };
                    return (
                      <tr key={p.id}>
                        <td>{formatDateTime(p.paidAt ?? p.createdAt)}</td>
                        <td>{PAYMENT_TYPE[p.type]?.label ?? p.type}</td>
                        <td>{PAYMENT_METHOD[p.method]?.label ?? p.method}</td>
                        <td className="r num">
                          {p.type === "REFUND"
                            ? `−${formatVND(p.amount)}`
                            : formatVND(p.amount)}
                        </td>
                        <td>
                          <span className={`status-badge status-badge--${pStatus.tone}`}>
                            {pStatus.label}
                          </span>
                        </td>
                        <td>{p.reference || "—"}</td>
                        <td>{p.note || "—"}</td>
                        <td>{p.createdByName ?? "—"}</td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </section>

      <Modal
        open={payOpen}
        title="Xác nhận đã thu tiền"
        onClose={() => !paySubmitting && setPayOpen(false)}
        footer={
          <>
            <button
              type="button"
              className="rental-btn"
              disabled={paySubmitting}
              onClick={() => setPayOpen(false)}
            >
              Đóng
            </button>
            <button
              type="button"
              className="rental-btn rental-btn--primary"
              disabled={paySubmitting}
              onClick={handleConfirmPayment}
            >
              {paySubmitting ? "Đang lưu..." : "Xác nhận"}
            </button>
          </>
        }
      >
        <p>
          Số tiền cần thu: <strong>{formatVND(detail.totalAmount)}</strong>
        </p>

        {detail.status === "EXPIRED" && (
          <div className="form-alert" role="alert" style={{ marginBottom: 12 }}>
            Đơn đã hết hạn. Chỉ xác nhận được nếu các bộ đồ vẫn còn trống.
          </div>
        )}

        <div className="rental-modal-field">
          <span>Hình thức thanh toán</span>
          <div style={{ display: "flex", gap: 16 }}>
            <label style={{ display: "flex", alignItems: "center", gap: 6 }}>
              <input
                type="radio"
                name="pay-method"
                value="CASH"
                checked={payMethod === "CASH"}
                onChange={() => setPayMethod("CASH")}
              />
              Tiền mặt
            </label>
            <label style={{ display: "flex", alignItems: "center", gap: 6 }}>
              <input
                type="radio"
                name="pay-method"
                value="BANK_TRANSFER"
                checked={payMethod === "BANK_TRANSFER"}
                onChange={() => setPayMethod("BANK_TRANSFER")}
              />
              Chuyển khoản
            </label>
          </div>
        </div>

        <div className="rental-modal-field">
          <label htmlFor="pay-ref-input">Mã giao dịch</label>
          <input
            id="pay-ref-input"
            type="text"
            value={payRef}
            onChange={(e) => {
              setPayRef(e.target.value);
              setPayFieldErrors((prev) => ({ ...prev, reference: "" }));
            }}
            style={{
              padding: "8px 12px",
              border: "1px solid var(--border)",
              borderRadius: 8,
              font: "inherit",
            }}
          />
          {payFieldErrors.reference && (
            <span className="field-error" role="alert">
              {payFieldErrors.reference}
            </span>
          )}
        </div>

        <div className="rental-modal-field">
          <label htmlFor="pay-note-input">Ghi chú</label>
          <textarea
            id="pay-note-input"
            value={payNote}
            onChange={(e) => {
              setPayNote(e.target.value);
              setPayFieldErrors((prev) => ({ ...prev, note: "" }));
            }}
          />
          {payFieldErrors.note && (
            <span className="field-error" role="alert">
              {payFieldErrors.note}
            </span>
          )}
        </div>

        {payError && (
          <div className="form-alert" role="alert" style={{ marginTop: 10 }}>
            {payError}
          </div>
        )}
      </Modal>

      <Modal
        open={cancelOpen}
        title="Hủy đơn"
        onClose={() => !cancelSubmitting && setCancelOpen(false)}
        footer={
          <>
            <button
              type="button"
              className="rental-btn"
              disabled={cancelSubmitting}
              onClick={() => setCancelOpen(false)}
            >
              Đóng
            </button>
            <button
              type="button"
              className="rental-btn rental-btn--danger"
              disabled={cancelSubmitting}
              onClick={handleConfirmCancel}
            >
              {cancelSubmitting ? "Đang hủy..." : "Xác nhận hủy"}
            </button>
          </>
        }
      >
        <p>
          {paidTotal > 0
            ? `Sẽ hoàn ${formatVND(paidTotal)} cho khách (ghi nhận chờ xử lý).`
            : "Đơn chưa thanh toán, không phát sinh hoàn tiền."}
        </p>

        <div className="rental-modal-field">
          <label htmlFor="staff-cancel-reason">Lý do hủy (bắt buộc, 3–255 ký tự)</label>
          <textarea
            id="staff-cancel-reason"
            value={cancelReason}
            onChange={(e) => {
              setCancelReason(e.target.value);
              setCancelReasonError("");
            }}
          />
          {cancelReasonError && (
            <span className="field-error" role="alert">
              {cancelReasonError}
            </span>
          )}
        </div>

        {cancelError && (
          <div className="form-alert" role="alert" style={{ marginTop: 10 }}>
            {cancelError}
          </div>
        )}
      </Modal>
    </div>
  );
}
