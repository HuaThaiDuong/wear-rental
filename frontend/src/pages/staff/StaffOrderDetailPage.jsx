import { useCallback, useEffect, useRef, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { api } from "../../api/client.js";
import DownloadButton from "../../components/DownloadButton.jsx";
import Modal from "../../components/Modal.jsx";
import OrderStatusBadge from "../../components/OrderStatusBadge.jsx";
import OrderEventsTimeline from "../../components/staff/OrderEventsTimeline.jsx";
import PaymentFields, { EMPTY_PAYMENT, paymentBody } from "../../components/staff/PaymentFields.jsx";
import PickupModal from "../../components/staff/PickupModal.jsx";
import ReturnModal from "../../components/staff/ReturnModal.jsx";
import SwapModal from "../../components/staff/SwapModal.jsx";
import ExtendModal from "../../components/rental/ExtendModal.jsx";
import ExtensionHistory from "../../components/rental/ExtensionHistory.jsx";
import { ITEM_STATUS } from "../../utils/catalog.js";
import { formatDate } from "../../utils/dates.js";
import { formatDateTime, formatVND } from "../../utils/format.js";
import {
  ORDER_CHANNEL,
  PAYMENT_METHOD,
  PAYMENT_PURPOSE,
  PAYMENT_STATUS,
  PAYMENT_TYPE,
  RETURN_CONDITION,
  isAwaitingPickupPayment,
  isStaleOrder,
} from "../../utils/orders.js";
import "../../styles/forms.css";
import "../../styles/my-rentals.css";
import "../../styles/staff-orders.css";
import "../../styles/staff-order-ops.css";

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
  const [actionError, setActionError] = useState("");
  const seq = useRef(0); // lần tải ngầm về sau một thao tác thì bỏ, không đè đơn mới bằng đơn cũ

  // Giao, đổi bộ, trả đồ: { type: "pickup" | "swap" | "return", line? }
  const [modal, setModal] = useState(null);

  // Modal xác nhận thu tiền
  const [payOpen, setPayOpen] = useState(false);
  const [payment, setPayment] = useState(EMPTY_PAYMENT);
  const [payNote, setPayNote] = useState("");
  const [payError, setPayError] = useState("");
  const [paySubmitting, setPaySubmitting] = useState(false);

  // Modal hủy đơn
  const [cancelOpen, setCancelOpen] = useState(false);
  const [cancelReason, setCancelReason] = useState("");
  const [cancelReasonError, setCancelReasonError] = useState("");
  const [cancelError, setCancelError] = useState("");
  const [cancelSubmitting, setCancelSubmitting] = useState(false);
  const [extendOpen, setExtendOpen] = useState(false);

  const loadDetail = useCallback(async () => {
    seq.current++;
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

  // Tải lại ngầm, không che trang và không đóng hộp thoại đang mở
  const refresh = async () => {
    const mine = ++seq.current;
    try {
      const data = await api.get(`/staff/orders/${id}`);
      if (mine === seq.current) setDetail(data);
    } catch {
      // Giữ số liệu đang có; thao tác tiếp theo sẽ báo lỗi nếu máy chủ vẫn hỏng
    }
  };

  const applyDetail = (updated, message) => {
    seq.current++;
    setDetail(updated);
    setActionError("");
    setInfo(message);
  };

  const handleStale = (message) => {
    setModal(null);
    setPayOpen(false);
    setCancelOpen(false);
    setInfo("");
    setActionError(`${message}. Đơn vừa được cập nhật ở nơi khác, đã tải lại.`);
    refresh();
  };

  const openModal = (next) => {
    setInfo("");
    setActionError("");
    setModal(next);
  };

  const openPayModal = () => {
    setPayment(EMPTY_PAYMENT);
    setPayNote("");
    setPayError("");
    setPayOpen(true);
  };

  const handleConfirmPayment = async () => {
    if (paySubmitting) return;
    setPayError("");
    setPaySubmitting(true);
    try {
      const updated = await api.post(`/staff/orders/${id}/confirm-payment`, {
        ...paymentBody(payment),
        note: payNote.trim() || null,
      });
      applyDetail(updated, "Đã xác nhận thu tiền");
      setPayOpen(false);
    } catch (err) {
      if (isStaleOrder(err)) handleStale(err.message);
      else setPayError(err?.message || "Không thể xác nhận thu tiền");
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
      applyDetail(updated, "Đã hủy đơn");
      setCancelOpen(false);
    } catch (err) {
      if (isStaleOrder(err)) handleStale(err.message);
      else setCancelError(err?.message || "Không thể hủy đơn");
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
  const hasContract = ["CONFIRMED", "PICKED_UP", "RETURNED", "COMPLETED"].includes(detail.status);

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
      {actionError && (
        <div className="form-alert" role="alert">
          {actionError}
        </div>
      )}

      <div className="so-head">
        <div>
          <div className="so-head__title">
            <h1>{detail.code}</h1>
            <OrderStatusBadge status={detail.status} awaitingPickup={isAwaitingPickupPayment(detail)} />
            {detail.overdue && (
              <span className="status-badge status-badge--danger">Quá hạn {detail.lateDays} ngày</span>
            )}
            <span className="pill p-mute">
              {ORDER_CHANNEL[detail.channel]?.label ?? detail.channel}
            </span>
          </div>
          <p className="so-head__sub">
            Tạo lúc {formatDateTime(detail.createdAt)}
            {detail.createdByName && ` bởi ${detail.createdByName}`}
          </p>
        </div>

        {(detail.canPickup || detail.canReturn || detail.canConfirmPayment || detail.canCancel || hasContract || detail.canExtend) && (
          <div className="so-head__actions">
            {detail.canPickup && (
              <button type="button" className="btn pri" onClick={() => openModal({ type: "pickup" })}>
                Giao đồ
              </button>
            )}
            {detail.canReturn && (
              <button type="button" className="btn pri" onClick={() => openModal({ type: "return" })}>
                Nhận trả đồ
              </button>
            )}
            {detail.canExtend && (
              <button type="button" className="btn" onClick={() => setExtendOpen(true)}>
                Gia hạn
              </button>
            )}
            {detail.canConfirmPayment && (
              <button type="button" className={detail.canPickup ? "btn" : "btn pri"} onClick={openPayModal}>
                Xác nhận đã thu tiền
              </button>
            )}
            {detail.canCancel && (
              <button type="button" className="btn" onClick={openCancelModal}>
                Hủy đơn
              </button>
            )}
            {hasContract && (
              <DownloadButton className="btn" path={`/staff/orders/${detail.id}/contract`} filename={`hop-dong-${detail.code}.pdf`}>
                Tải hợp đồng
              </DownloadButton>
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
            {detail.pickedUpAt && (
              <p>
                Đã giao đồ lúc {formatDateTime(detail.pickedUpAt)}
                {detail.pickedUpByName && ` bởi ${detail.pickedUpByName}`}
              </p>
            )}
            {detail.returnedAt && <p>Trả đủ đồ lúc {formatDateTime(detail.returnedAt)}</p>}
            {detail.completedAt && <p>Hoàn tất lúc {formatDateTime(detail.completedAt)}</p>}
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
                  <th>Tình trạng trả</th>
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
                      {item.canSwap && (
                        <button type="button" className="btn sm ops-swap-btn" onClick={() => openModal({ type: "swap", line: item })}>
                          Đổi bộ
                        </button>
                      )}
                    </td>
                    <td>{ITEM_STATUS[item.itemStatus] ?? item.itemStatus}</td>
                    <td>{item.active ? "Đang giữ" : "Đã nhả"}</td>
                    <td><ReturnCell item={item} /></td>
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
            {detail.discountAmount > 0 && (
              <div className="so-money__row so-money__row--discount">
                <span>Giảm giá ({detail.voucherCode})</span>
                <span>−{formatVND(detail.discountAmount)}</span>
              </div>
            )}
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

      {detail.settlement && <SettlementCard settlement={detail.settlement} status={detail.status} />}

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
                    <th>Mục đích</th>
                    <th>Hình thức</th>
                    <th className="r">Số tiền</th>
                    <th>Trạng thái</th>
                    <th>Mã GD</th>
                    <th>Ghi chú</th>
                    <th>Người ghi</th>
                    <th>Người xử lý</th>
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
                        <td>{PAYMENT_PURPOSE[p.purpose]?.label ?? p.purpose}</td>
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
                        <td>{p.processedByName ?? "—"}</td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </section>

      <ExtensionHistory extensions={detail.extensions} variant="staff" />

      <section className="card">
        <div className="cardh">
          <h2>Lịch sử đơn</h2>
        </div>
        <div className="card__body">
          <OrderEventsTimeline events={detail.events} />
        </div>
      </section>

      {modal?.type === "pickup" && (
        <PickupModal
          order={detail}
          onClose={() => setModal(null)}
          onRefresh={refresh}
          onStale={handleStale}
          onSwapped={(updated) => applyDetail(updated, "Đã đổi bộ")}
          onDone={(updated) => {
            applyDetail(updated, "Đã giao đồ cho khách");
            setModal(null);
          }}
        />
      )}
      {modal?.type === "swap" && (
        <SwapModal
          orderId={detail.id}
          line={modal.line}
          onClose={() => setModal(null)}
          onStale={handleStale}
          onSwapped={(updated) => {
            applyDetail(updated, "Đã đổi bộ");
            setModal(null);
          }}
        />
      )}
      {modal?.type === "return" && (
        <ReturnModal
          order={detail}
          onClose={() => setModal(null)}
          onStale={handleStale}
          onDone={(updated) => {
            applyDetail(updated, updated.status === "PICKED_UP" ? "Đã nhận trả một phần đơn" : "Đã nhận trả đủ đồ");
            setModal(null);
          }}
        />
      )}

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

        <PaymentFields id="pay" value={payment} onChange={setPayment} />

        <div className="rental-modal-field">
          <label htmlFor="pay-note-input">Ghi chú</label>
          <textarea
            id="pay-note-input"
            maxLength={255}
            value={payNote}
            onChange={(e) => setPayNote(e.target.value)}
          />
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

      <ExtendModal
        open={extendOpen}
        orderId={detail.id}
        mode="staff"
        onClose={() => setExtendOpen(false)}
        onDone={(updated) => {
          applyDetail(updated, `Đã gia hạn tới ${formatDate(updated.endDate)}`);
          setExtendOpen(false);
        }}
      />
    </div>
  );
}

// Kết quả kiểm tra một bộ lúc trả
function ReturnCell({ item }) {
  if (!item.returnedAt) return "—";
  const condition = RETURN_CONDITION[item.returnCondition] ?? { label: item.returnCondition, tone: "neutral" };
  return (
    <>
      <span className={`status-badge status-badge--${condition.tone}`}>{condition.label}</span>
      <span className="sub">{formatDateTime(item.returnedAt)}</span>
      {item.lateFee > 0 && <span className="sub">Trễ {item.lateDays} ngày: {formatVND(item.lateFee)}</span>}
      {item.damageFee > 0 && <span className="sub">Phí hư hỏng, mất: {formatVND(item.damageFee)}</span>}
      {item.inspectionNote && <span className="sub ops-note">{item.inspectionNote}</span>}
    </>
  );
}

function SettlementCard({ settlement: s, status }) {
  const waiting = status === "RETURNED";
  return (
    <section className="card">
      <div className="cardh">
        <h2>Quyết toán</h2>
        <span className={`status-badge status-badge--${waiting ? "warning" : "success"}`}>
          {waiting ? "Chờ xử lý" : "Đã xong"}
        </span>
      </div>
      <div className="card__body">
        <dl className="ops-money">
          <dt>Tiền cọc</dt>
          <dd>{formatVND(s.deposit)}</dd>
          <dt>Phí trễ</dt>
          <dd>{formatVND(s.lateFee)}</dd>
          <dt>Phí hư hỏng, mất đồ</dt>
          <dd>{formatVND(s.damageFee)}</dd>
          <dt className="ops-money__total">{s.extraCharge > 0 ? "Thu thêm của khách" : "Hoàn cọc cho khách"}</dt>
          <dd className="ops-money__total">{formatVND(s.extraCharge > 0 ? s.extraCharge : s.depositRefund)}</dd>
        </dl>
        {waiting && <p className="so-head__sub">Đơn hoàn tất sau khi quản trị xử lý khoản này ở trang Thanh toán.</p>}
      </div>
    </section>
  );
}
