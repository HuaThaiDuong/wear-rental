import { useCallback, useEffect, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { api } from "../../api/client.js";
import { useCart } from "../../cart/CartContext.jsx";
import OrderStatusBadge from "../../components/OrderStatusBadge.jsx";
import { formatDate } from "../../utils/dates.js";
import { formatVND } from "../../utils/format.js";
import { isAwaitingPickupPayment } from "../../utils/orders.js";
import "../../styles/flows.css";
import "../../styles/my-rentals.css";

export default function PaymentResultPage() {
  const { orderId } = useParams();
  const navigate = useNavigate();
  const { refresh: refreshCart } = useCart();

  const [order, setOrder] = useState(null);
  const [loading, setLoading] = useState(true);
  const [checking, setChecking] = useState(false);
  const [notFound, setNotFound] = useState(false);
  const [error, setError] = useState("");
  const [actionError, setActionError] = useState("");
  const [reordering, setReordering] = useState(false);

  const checkPayment = useCallback(
    async ({ initial = false } = {}) => {
      if (initial) {
        setLoading(true);
      } else {
        setChecking(true);
      }
      setNotFound(false);
      setError("");
      setActionError("");
      try {
        const data = await api.post(`/me/orders/${orderId}/payment/refresh`);
        setOrder(data);
      } catch (err) {
        if (err?.status === 404 || err?.code === "NOT_FOUND") {
          setNotFound(true);
        } else {
          setError(err?.message || "Không kiểm tra được trạng thái thanh toán");
        }
      } finally {
        if (initial) {
          setLoading(false);
        } else {
          setChecking(false);
        }
      }
    },
    [orderId]
  );

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setNotFound(false);
    setError("");
    setActionError("");

    api
      .post(`/me/orders/${orderId}/payment/refresh`)
      .then((data) => {
        if (!cancelled) setOrder(data);
      })
      .catch((err) => {
        if (cancelled) return;
        if (err?.status === 404 || err?.code === "NOT_FOUND") {
          setNotFound(true);
        } else {
          setError(err?.message || "Không kiểm tra được trạng thái thanh toán");
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [orderId]);

  const handleReorder = async () => {
    if (reordering || !order) return;
    setActionError("");
    setReordering(true);
    try {
      const { added, skipped } = await api.post(`/me/orders/${order.id}/reorder`);
      if (added > 0) {
        await refreshCart();
        const skippedText = skipped > 0 ? `, ${skipped} món không còn đặt được` : "";
        navigate("/cart", { state: { notice: `Đã thêm ${added} món vào giỏ${skippedText}` } });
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
          <div className="flow-card payment-result">
            <p className="payment-result__loading">Đang kiểm tra thanh toán...</p>
          </div>
        </div>
      </main>
    );
  }

  if (notFound) {
    return (
      <main className="container flow-page">
        <div className="rental-detail">
          <div className="flow-card rental-card payment-result">
            <h1>Không tìm thấy đơn thuê</h1>
            <p className="rental-meta">Đơn thuê không tồn tại hoặc không thuộc tài khoản của bạn.</p>
            <div className="payment-result__actions">
              <Link className="rental-btn rental-btn--primary" to="/account/rentals">
                Về đơn thuê của tôi
              </Link>
            </div>
          </div>
        </div>
      </main>
    );
  }

  if (error && !order) {
    return (
      <main className="container flow-page">
        <div className="rental-detail">
          <div className="flow-card rental-card payment-result">
            <div className="form-alert" role="alert">
              {error}
            </div>
            <div className="payment-result__actions">
              <button
                type="button"
                className="rental-btn rental-btn--primary"
                disabled={checking}
                onClick={() => checkPayment({ initial: true })}
              >
                Thử lại
              </button>
              <Link className="rental-btn" to="/account/rentals">
                Về đơn thuê của tôi
              </Link>
            </div>
          </div>
        </div>
      </main>
    );
  }

  if (!order) return null;

  const awaitingPickup = isAwaitingPickupPayment(order);
  const storeAddress = order.store
    ? [order.store.address, order.store.city].filter(Boolean).join(", ")
    : "";

  return (
    <main className="container flow-page">
      <div className="rental-detail">
        <section className="flow-card rental-card payment-result">
          {error && (
            <div className="form-alert" role="alert">
              {error}
            </div>
          )}
          {actionError && (
            <div className="form-alert" role="alert">
              {actionError}
            </div>
          )}

          {order.status === "CONFIRMED" && (
            <>
              <div className="payment-result__head">
                <span className="payment-result__icon payment-result__icon--success" aria-hidden="true">
                  <svg viewBox="0 0 24 24" width="28" height="28" fill="none" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round">
                    <path d="M20 6 9 17l-5-5" />
                  </svg>
                </span>
                <div>
                  <span className="flow-kicker">KẾT QUẢ THANH TOÁN</span>
                  <h1>Đặt thuê thành công</h1>
                  <p className="rental-meta">
                    Mã đơn <strong>{order.code}</strong>
                    {!awaitingPickup && (
                      <> · Tổng thanh toán <strong>{formatVND(order.totalAmount)}</strong></>
                    )}
                  </p>
                  {awaitingPickup && (
                    <p className="rental-meta">
                      Thanh toán khi nhận đồ: <strong>{formatVND(order.totalAmount)}</strong>
                    </p>
                  )}
                </div>
              </div>

              <div className="rental-info-grid payment-result__box">
                <p>
                  <strong>
                    Nhận {formatDate(order.startDate)} – Trả {formatDate(order.endDate)}
                  </strong>
                  {order.rentalDays ? ` · ${order.rentalDays} ngày` : ""}
                </p>
                {order.store && (
                  <>
                    <p>
                      Nhận đồ tại: <strong>{order.store.name}</strong>
                      {storeAddress ? ` – ${storeAddress}` : ""}
                    </p>
                    {order.store.openingHours && (
                      <p>Giờ mở cửa: {order.store.openingHours}</p>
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

              <div className="payment-result__actions">
                <Link className="rental-btn rental-btn--primary" to={`/account/rentals/${order.id}`}>
                  Xem đơn
                </Link>
                <Link className="rental-btn" to="/products">
                  Tiếp tục xem đồ
                </Link>
              </div>
            </>
          )}

          {order.status === "PENDING_PAYMENT" && (
            <>
              <div className="rental-head">
                <div>
                  <span className="flow-kicker">KẾT QUẢ THANH TOÁN</span>
                  <h1>{order.code}</h1>
                </div>
                <OrderStatusBadge status={order.status} />
              </div>

              <div className="rental-alert rental-alert--warning">
                <p>Chưa nhận được thanh toán. Nếu bạn vừa thanh toán trên VNPay, vui lòng đợi ít phút rồi bấm Kiểm tra lại.</p>
              </div>

              <div className="payment-result__actions">
                <Link className="rental-btn rental-btn--primary" to={`/payment/${order.id}`}>
                  Quay lại trang thanh toán
                </Link>
                <button
                  type="button"
                  className="rental-btn"
                  disabled={checking}
                  onClick={() => checkPayment()}
                >
                  {checking ? "Đang kiểm tra..." : "Kiểm tra lại"}
                </button>
              </div>
            </>
          )}

          {order.status === "EXPIRED" && (
            <>
              <div className="rental-head">
                <div>
                  <span className="flow-kicker">KẾT QUẢ THANH TOÁN</span>
                  <h1>{order.code}</h1>
                </div>
                <OrderStatusBadge status={order.status} />
              </div>

              <div className="rental-alert rental-alert--neutral">
                <p>Đơn đã hết thời gian giữ đồ</p>
              </div>

              <div className="payment-result__actions">
                <button
                  type="button"
                  className="rental-btn rental-btn--primary"
                  disabled={reordering}
                  onClick={handleReorder}
                >
                  {reordering ? "Đang thêm vào giỏ..." : "Đặt lại"}
                </button>
                <Link className="rental-btn" to={`/account/rentals/${order.id}`}>
                  Xem đơn
                </Link>
              </div>
            </>
          )}

          {order.status === "CANCELLED" && (
            <>
              <div className="rental-head">
                <div>
                  <span className="flow-kicker">KẾT QUẢ THANH TOÁN</span>
                  <h1>{order.code}</h1>
                </div>
                <OrderStatusBadge status={order.status} />
              </div>

              <div className="rental-alert rental-alert--danger">
                <div className="rental-info-grid">
                  <p>Đơn đã bị hủy</p>
                  {order.cancelReason && <p>Lý do: {order.cancelReason}</p>}
                </div>
              </div>

              <div className="payment-result__actions">
                <button
                  type="button"
                  className="rental-btn rental-btn--primary"
                  disabled={reordering}
                  onClick={handleReorder}
                >
                  {reordering ? "Đang thêm vào giỏ..." : "Đặt lại"}
                </button>
                <Link className="rental-btn" to={`/account/rentals/${order.id}`}>
                  Xem đơn
                </Link>
              </div>
            </>
          )}

          {order.status !== "CONFIRMED" &&
            order.status !== "PENDING_PAYMENT" &&
            order.status !== "EXPIRED" &&
            order.status !== "CANCELLED" && (
              <>
                <div className="rental-head">
                  <div>
                    <span className="flow-kicker">KẾT QUẢ THANH TOÁN</span>
                    <h1>{order.code}</h1>
                  </div>
                  <OrderStatusBadge status={order.status} />
                </div>

                <div className="payment-result__actions">
                  <Link className="rental-btn rental-btn--primary" to={`/account/rentals/${order.id}`}>
                    Xem đơn
                  </Link>
                </div>
              </>
            )}
        </section>
      </div>
    </main>
  );
}
