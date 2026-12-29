import { useCallback, useEffect, useState } from "react";
import { Link, useNavigate, useParams, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import { useCart } from "../../cart/CartContext.jsx";
import Countdown from "../../components/Countdown.jsx";
import DownloadButton from "../../components/DownloadButton.jsx";
import Modal from "../../components/Modal.jsx";
import OrderStatusBadge from "../../components/OrderStatusBadge.jsx";
import OrderReviews from "../../components/reviews/OrderReviews.jsx";
import ExtendModal from "../../components/rental/ExtendModal.jsx";
import ExtensionHistory from "../../components/rental/ExtensionHistory.jsx";
import { formatDate } from "../../utils/dates.js";
import { formatDateTime, formatVND } from "../../utils/format.js";
import { RETURN_CONDITION, isAwaitingPickupPayment } from "../../utils/orders.js";
import "../../styles/forms.css";
import "../../styles/my-rentals.css";

const CANCELLED_BY_LABEL = {
  CUSTOMER: "Bạn",
  STAFF: "Cửa hàng",
  SYSTEM: "Hệ thống",
};

// Gom các bộ giống nhau (cùng productId, size, color) thành 1 dòng "× N", giữ nguyên thứ tự API.
// Đơn đã có bộ được trả thì để riêng từng bộ: mỗi bộ có tình trạng và phí riêng
function groupOrderItems(items) {
  const map = new Map();
  const separate = items?.some((item) => item.returnedAt);
  for (const item of Array.isArray(items) ? items : []) {
    const key = separate ? item.id : `${item.productId}::${item.size ?? ""}::${item.color ?? ""}`;
    const existing = map.get(key);
    if (existing) {
      existing.quantity += 1;
      existing.totalRentalFee += Number(item.rentalFee ?? 0);
    } else {
      map.set(key, {
        ...item,
        key,
        quantity: 1,
        totalRentalFee: Number(item.rentalFee ?? 0),
      });
    }
  }
  return Array.from(map.values());
}

export default function MyRentalDetailPage() {
  const { id } = useParams();
  const [searchParams, setSearchParams] = useSearchParams();
  const navigate = useNavigate();
  const { refresh: refreshCart } = useCart();

  const [order, setOrder] = useState(null);
  const [loading, setLoading] = useState(true);
  const [notFound, setNotFound] = useState(false);
  const [loadError, setLoadError] = useState("");
  const [notice, setNotice] = useState("");
  const [actionError, setActionError] = useState("");

  const [cancelOpen, setCancelOpen] = useState(false);
  const [cancelReason, setCancelReason] = useState("");
  const [cancelReasonError, setCancelReasonError] = useState("");
  const [cancelModalError, setCancelModalError] = useState("");
  const [cancelling, setCancelling] = useState(false);
  const [reordering, setReordering] = useState(false);
  const [extendOpen, setExtendOpen] = useState(false);

  const clearExtensionParam = () => {
    if (!searchParams.has("extension")) return;
    const next = new URLSearchParams(searchParams);
    next.delete("extension");
    setSearchParams(next, { replace: true });
  };

  const loadOrder = useCallback(async () => {
    setLoading(true);
    setNotFound(false);
    setLoadError("");
    try {
      const data = await api.get(`/me/orders/${id}`);
      setOrder(data);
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
    loadOrder();
  }, [loadOrder]);

  // Bấm Back từ trang VNPay: trình duyệt khôi phục nguyên trang cũ, hộp gia hạn vẫn đang ở trạng thái chuyển thanh toán
  useEffect(() => {
    const onPageShow = (event) => {
      if (!event.persisted) return;
      setExtendOpen(false);
      loadOrder();
    };
    window.addEventListener("pageshow", onPageShow);
    return () => window.removeEventListener("pageshow", onPageShow);
  }, [loadOrder]);

  const openCancelModal = () => {
    setCancelReason("");
    setCancelReasonError("");
    setCancelModalError("");
    setCancelOpen(true);
  };

  const handleConfirmCancel = async () => {
    if (cancelling) return;
    if (cancelReason.length > 255) {
      setCancelReasonError("Lý do tối đa 255 ký tự");
      return;
    }
    setCancelReasonError("");
    setCancelModalError("");
    setCancelling(true);
    try {
      const trimmed = cancelReason.trim();
      const body = trimmed ? { reason: trimmed } : {};
      const updated = await api.post(`/me/orders/${id}/cancel`, body);
      setOrder(updated);
      setCancelOpen(false);
      setActionError("");
      setNotice("Đã hủy đơn");
    } catch (err) {
      setCancelModalError(err?.message || "Không thể hủy đơn");
    } finally {
      setCancelling(false);
    }
  };

  const handleReorder = async () => {
    if (reordering) return;
    setActionError("");
    setNotice("");
    setReordering(true);
    try {
      const res = await api.post(`/me/orders/${id}/reorder`);
      if (res.added > 0) {
        await refreshCart();
        const skippedText = res.skipped ? ` (bỏ qua ${res.skipped} món)` : "";
        navigate("/cart", {
          state: { notice: `Đã thêm ${res.added} món vào giỏ${skippedText}` },
        });
        return;
      }
      setActionError("Không thêm được món nào (hết đồ, ngày đã qua hoặc sản phẩm tạm ngừng)");
    } catch (err) {
      setActionError(err?.message || "Không thể đặt lại đơn");
    } finally {
      setReordering(false);
    }
  };

  if (loading) {
    return (
      <main className="container flow-page">
        <div className="rental-detail">
          <div className="flow-card">Đang tải chi tiết đơn thuê...</div>
        </div>
      </main>
    );
  }

  if (notFound) {
    return (
      <main className="container flow-page">
        <div className="rental-detail">
          <div className="flow-card rental-card">
            <h1>Không tìm thấy đơn thuê</h1>
            <p className="rental-meta">Đơn thuê không tồn tại hoặc không thuộc tài khoản của bạn.</p>
            <div>
              <Link className="rental-btn rental-btn--primary" to="/account/rentals">
                Về đơn thuê của tôi
              </Link>
            </div>
          </div>
        </div>
      </main>
    );
  }

  if (loadError) {
    return (
      <main className="container flow-page">
        <div className="rental-detail">
          <Link className="rental-back" to="/account/rentals">
            ← Đơn thuê của tôi
          </Link>
          <div className="form-alert" role="alert">
            {loadError}
          </div>
          <div>
            <button type="button" className="rental-btn" onClick={loadOrder}>
              Thử lại
            </button>
          </div>
        </div>
      </main>
    );
  }

  if (!order) return null;

  const groupedItems = groupOrderItems(order.items);
  const canCancel = Boolean(order.cancellation?.allowed);
  const canReorder = order.status === "EXPIRED" || order.status === "CANCELLED";
  const hasContract = ["CONFIRMED", "PICKED_UP", "RETURNED", "COMPLETED"].includes(order.status);
  const canExtend = Boolean(order.canExtend);
  const showActions = canCancel || canReorder || hasContract || canExtend;
  const awaitingPickup = isAwaitingPickupPayment(order);
  const extParamId = searchParams.get("extension");
  const returnedExtension = extParamId
    ? (order.extensions ?? []).find((e) => String(e.id) === extParamId) ?? null
    : null;

  return (
    <main className="container flow-page">
      <div className="rental-detail">
        <Link className="rental-back" to="/account/rentals">
          ← Đơn thuê của tôi
        </Link>

        {notice && (
          <div className="form-info" role="status">
            {notice}
          </div>
        )}
        {actionError && (
          <div className="form-alert" role="alert">
            {actionError}
          </div>
        )}

        {returnedExtension && (
          <ExtensionReturnBanner
            extension={returnedExtension}
            canExtend={canExtend}
            onRecheck={loadOrder}
            onExtend={() => {
              clearExtensionParam();
              setExtendOpen(true);
            }}
            onDismiss={clearExtensionParam}
          />
        )}

        {/* Khối 1: đầu đơn + hộp trạng thái */}
        <section className="flow-card rental-card">
          <div className="rental-head">
            <div>
              <span className="flow-kicker">ĐƠN THUÊ</span>
              <h1>{order.code}</h1>
              <p className="rental-meta">Đặt lúc {formatDateTime(order.createdAt)}</p>
            </div>
            <span className="status-badges">
              <OrderStatusBadge status={order.status} awaitingPickup={awaitingPickup} />
              {order.overdue && (
                <span className="status-badge status-badge--danger">Quá hạn {order.lateDays} ngày</span>
              )}
            </span>
          </div>

          {order.canPay && (
            <div className="rental-alert rental-alert--warning">
              <p>
                Chờ thanh toán – còn <Countdown to={order.holdExpiresAt} onExpire={loadOrder} />
              </p>
              <Link className="rental-btn rental-btn--primary" to={`/payment/${order.id}`}>
                Thanh toán
              </Link>
            </div>
          )}

          {order.status === "EXPIRED" && (
            <div className="rental-alert rental-alert--neutral">
              <p>Đơn đã hết hạn thanh toán, đồ đã được nhả cho khách khác.</p>
            </div>
          )}

          {order.status === "CANCELLED" && (
            <div className="rental-alert rental-alert--danger">
              <div className="rental-info-grid">
                <p>
                  Đã hủy lúc {formatDateTime(order.cancelledAt)} bởi{" "}
                  {CANCELLED_BY_LABEL[order.cancelledBy] ?? order.cancelledBy}
                </p>
                {order.cancelReason && <p>Lý do: {order.cancelReason}</p>}
                {order.cancelFee != null && <p>Phí hủy: {formatVND(order.cancelFee)}</p>}
                {order.refundAmount != null && <p>Số tiền được hoàn: {formatVND(order.refundAmount)}</p>}
              </div>
            </div>
          )}
        </section>

        {/* Khối 2: thời gian & nơi nhận */}
        <section className="flow-card rental-card">
          <h2 className="rental-card__title">Thời gian &amp; nơi nhận</h2>
          <div className="rental-info-grid">
            <p>
              <strong>
                Nhận {formatDate(order.startDate)} – Trả {formatDate(order.endDate)} · {order.rentalDays} ngày
              </strong>
            </p>
            {order.pickedUpAt && <p>Đã nhận đồ lúc {formatDateTime(order.pickedUpAt)}</p>}
            {order.returnedAt && <p>Đã trả đủ đồ lúc {formatDateTime(order.returnedAt)}</p>}
            {order.store && (
              <>
                <p>
                  <strong>{order.store.name}</strong>
                </p>
                <p>
                  {[order.store.address, order.store.city].filter(Boolean).join(", ")}
                </p>
                {order.store.openingHours && <p>Giờ mở cửa: {order.store.openingHours}</p>}
                {order.store.phone && (
                  <p>
                    SĐT:{" "}
                    <a className="flow-link" href={`tel:${order.store.phone}`}>
                      {order.store.phone}
                    </a>
                  </p>
                )}
                {order.store.mapUrl && (
                  <p>
                    <a
                      className="flow-link"
                      href={order.store.mapUrl}
                      target="_blank"
                      rel="noopener noreferrer"
                    >
                      Xem bản đồ
                    </a>
                  </p>
                )}
              </>
            )}
          </div>
        </section>

        {/* Khối 3: trang phục */}
        <section className="flow-card rental-card">
          <h2 className="rental-card__title">Trang phục</h2>
          <ul className="rental-items">
            {groupedItems.map((group) => (
              <li
                className="rental-item"
                key={group.key}
              >
                {group.thumbnailUrl ? (
                  <img
                    className="rental-item__thumb"
                    src={group.thumbnailUrl}
                    alt={group.productName}
                  />
                ) : (
                  <div className="rental-item__thumb rental-item__thumb--empty">Không có ảnh</div>
                )}
                <div className="rental-item__body">
                  <Link className="rental-item__name" to={`/products/${group.productSlug}`}>
                    {group.productName}
                    {group.quantity > 1 ? ` × ${group.quantity}` : ""}
                  </Link>
                  <p className="rental-item__sub">
                    Size {group.size}
                    {group.color ? ` · ${group.color}` : ""} · {formatVND(group.pricePerDay)}/ngày
                  </p>
                  {group.returnedAt && <ReturnInfo item={group} />}
                </div>
                <span className="rental-item__price">{formatVND(group.totalRentalFee)}</span>
              </li>
            ))}
          </ul>
        </section>

        {/* Khối 4: thanh toán & người nhận */}
        <section className="flow-card rental-card">
          <h2 className="rental-card__title">Thanh toán &amp; người nhận</h2>
          <div className="rental-money">
            <div className="rental-money__row">
              <span>Tiền thuê</span>
              <span>{formatVND(order.rentalFee)}</span>
            </div>
            {order.discountAmount > 0 && (
              <div className="rental-money__row rental-money__row--discount">
                <span>Giảm giá ({order.voucherCode})</span>
                <span>−{formatVND(order.discountAmount)}</span>
              </div>
            )}
            <div className="rental-money__row">
              <span>Tiền cọc</span>
              <span>{formatVND(order.depositAmount)}</span>
            </div>
            <div className="rental-money__row rental-money__row--total">
              <span>Tổng</span>
              <span>{formatVND(order.totalAmount)}</span>
            </div>
          </div>
          {order.paidAt && <p className="rental-meta">Đã thanh toán lúc {formatDateTime(order.paidAt)}</p>}
          <div className="rental-info-grid">
            <p>
              Người nhận: <strong>{order.customerName}</strong> · {order.customerPhone}
            </p>
            {order.note && <p>Ghi chú: {order.note}</p>}
          </div>
        </section>

        {/* Quyết toán cọc: chỉ có sau khi trả bộ cuối cùng */}
        {order.depositRefund != null && <Settlement order={order} />}

        {["RETURNED", "COMPLETED"].includes(order.status) && <OrderReviews orderId={order.id} />}

        <ExtensionHistory extensions={order.extensions} />

        {/* Khối 5: thao tác */}
        {showActions && (
          <div className="rental-actions">
            {canExtend && (
              <button
                type="button"
                className="rental-btn rental-btn--primary"
                onClick={() => {
                  clearExtensionParam();
                  setExtendOpen(true);
                }}
              >
                Gia hạn
              </button>
            )}
            {hasContract && (
              <DownloadButton className="rental-btn" path={`/me/orders/${order.id}/contract`} filename={`hop-dong-${order.code}.pdf`}>
                Tải hợp đồng
              </DownloadButton>
            )}
            {canCancel && (
              <button type="button" className="rental-btn rental-btn--danger" onClick={openCancelModal}>
                Hủy đơn
              </button>
            )}
            {canReorder && (
              <button
                type="button"
                className="rental-btn rental-btn--primary"
                disabled={reordering}
                onClick={handleReorder}
              >
                {reordering ? "Đang thêm vào giỏ..." : "Đặt lại"}
              </button>
            )}
          </div>
        )}
      </div>

      <Modal
        open={cancelOpen}
        title={`Hủy đơn ${order.code}`}
        onClose={() => !cancelling && setCancelOpen(false)}
        footer={
          <>
            <button
              type="button"
              className="rental-btn"
              disabled={cancelling}
              onClick={() => setCancelOpen(false)}
            >
              Không hủy
            </button>
            <button
              type="button"
              className="rental-btn rental-btn--danger"
              disabled={cancelling}
              onClick={handleConfirmCancel}
            >
              {cancelling ? "Đang hủy..." : "Xác nhận hủy"}
            </button>
          </>
        }
      >
        {order.status === "PENDING_PAYMENT" ? (
          <p>Đơn chưa thanh toán, hủy không mất phí.</p>
        ) : awaitingPickup ? (
          <p>Hủy miễn phí, bạn chưa thanh toán đơn này.</p>
        ) : (
          <>
            <p>
              Hủy bây giờ: phí {formatVND(order.cancellation?.cancelFee ?? 0)}, hoàn{" "}
              {formatVND(order.cancellation?.refundAmount ?? 0)}.
            </p>
            {order.cancellation?.freeUntil && (
              <p className="rental-meta">
                Hủy miễn phí trước {formatDateTime(order.cancellation.freeUntil)}.
              </p>
            )}
          </>
        )}

        <div className="rental-modal-field">
          <label htmlFor="cancel-reason-input">Lý do (không bắt buộc)</label>
          <textarea
            id="cancel-reason-input"
            value={cancelReason}
            onChange={(e) => {
              setCancelReason(e.target.value);
              if (e.target.value.length <= 255) setCancelReasonError("");
            }}
            placeholder="Nhập lý do hủy đơn nếu có..."
            aria-invalid={Boolean(cancelReasonError)}
          />
          <span className="rental-modal-field__count">{cancelReason.length}/255</span>
          {cancelReasonError && (
            <span className="field-error" role="alert">
              {cancelReasonError}
            </span>
          )}
        </div>

        {cancelModalError && (
          <div className="form-alert" role="alert" style={{ marginTop: 10 }}>
            {cancelModalError}
          </div>
        )}
      </Modal>

      <ExtendModal
        open={extendOpen}
        orderId={order.id}
        mode="customer"
        onClose={() => setExtendOpen(false)}
      />
    </main>
  );
}

// Tình trạng và phí của một bộ đã trả
function ReturnInfo({ item }) {
  const condition = RETURN_CONDITION[item.returnCondition] ?? { label: item.returnCondition, tone: "neutral" };
  return (
    <div className="rental-return">
      <p>
        <span className={`status-badge status-badge--${condition.tone}`}>{condition.label}</span>
        <span>Trả lúc {formatDateTime(item.returnedAt)}</span>
      </p>
      {item.lateFee > 0 && <p>Phí trả trễ {item.lateDays} ngày: {formatVND(item.lateFee)}</p>}
      {item.damageFee > 0 && (
        <p>{item.returnCondition === "LOST" ? "Phí mất đồ" : "Phí hư hỏng"}: {formatVND(item.damageFee)}</p>
      )}
      {item.inspectionNote && <p>Ghi chú: {item.inspectionNote}</p>}
    </div>
  );
}

function Settlement({ order }) {
  const done = order.status === "COMPLETED";
  const extra = order.extraCharge > 0;
  return (
    <section className="flow-card rental-card">
      <h2 className="rental-card__title">Quyết toán tiền cọc</h2>
      <div className="rental-money">
        <div className="rental-money__row">
          <span>Tiền cọc</span>
          <span>{formatVND(order.depositAmount)}</span>
        </div>
        <div className="rental-money__row">
          <span>Phí trả trễ</span>
          <span>{formatVND(order.lateFee)}</span>
        </div>
        <div className="rental-money__row">
          <span>Phí hư hỏng, mất đồ</span>
          <span>{formatVND(order.damageFee)}</span>
        </div>
        <div className="rental-money__row rental-money__row--total">
          <span>{extra ? "Phí thu thêm" : "Cọc hoàn lại"}</span>
          <span>{formatVND(extra ? order.extraCharge : order.depositRefund)}</span>
        </div>
      </div>
      {!done && (
        <p className="rental-meta">
          {extra ? "Cửa hàng sẽ liên hệ để thu khoản này." : "Cửa hàng đang xử lý khoản hoàn cọc này."}
        </p>
      )}
    </section>
  );
}

function ExtensionReturnBanner({ extension, canExtend, onRecheck, onExtend, onDismiss }) {
  const { status, newEndDate, failReason, fee } = extension;

  if (status === "APPLIED") {
    return (
      <div className="ext-banner ext-banner--applied" role="status">
        <div className="ext-banner__body">
          <p>
            <strong>Gia hạn thành công, ngày trả mới {formatDate(newEndDate)}</strong>
          </p>
        </div>
        <div className="ext-banner__actions">
          <button type="button" className="rental-btn" onClick={onDismiss}>
            Đóng
          </button>
        </div>
      </div>
    );
  }

  if (status === "PENDING") {
    return (
      <div className="ext-banner ext-banner--pending" role="status">
        <div className="ext-banner__body">
          <p>Chưa nhận được thanh toán, vui lòng đợi ít phút</p>
        </div>
        <div className="ext-banner__actions">
          <button type="button" className="rental-btn rental-btn--primary" onClick={onRecheck}>
            Kiểm tra lại
          </button>
          <button type="button" className="rental-btn" onClick={onDismiss}>
            Đóng
          </button>
        </div>
      </div>
    );
  }

  if (status === "CANCELLED" || status === "EXPIRED") {
    return (
      <div className="ext-banner ext-banner--neutral" role="status">
        <div className="ext-banner__body">
          <p>Bạn chưa thanh toán, ngày trả chưa thay đổi</p>
        </div>
        <div className="ext-banner__actions">
          {canExtend && (
            <button type="button" className="rental-btn rental-btn--primary" onClick={onExtend}>
              Gia hạn
            </button>
          )}
          <button type="button" className="rental-btn" onClick={onDismiss}>
            Đóng
          </button>
        </div>
      </div>
    );
  }

  if (status === "FAILED") {
    return (
      <div className="ext-banner ext-banner--failed" role="alert">
        <div className="ext-banner__body">
          {failReason && (
            <p>
              <strong>{failReason}</strong>
            </p>
          )}
          <p>Cửa hàng sẽ hoàn lại {formatVND(fee)}</p>
        </div>
        <div className="ext-banner__actions">
          <button type="button" className="rental-btn" onClick={onDismiss}>
            Đóng
          </button>
        </div>
      </div>
    );
  }

  return null;
}
