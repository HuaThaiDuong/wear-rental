import { useCallback, useEffect, useRef, useState } from "react";
import { Link, Navigate, useNavigate, useParams } from "react-router-dom";
import { api } from "../../api/client.js";
import { useCart } from "../../cart/CartContext.jsx";
import Countdown from "../../components/Countdown.jsx";
import Modal from "../../components/Modal.jsx";
import OrderStatusBadge from "../../components/OrderStatusBadge.jsx";
import { formatVND } from "../../utils/format.js";
import { CartMoney, CartThumb, datesLabel, variantLabel } from "../cart/CartPage.jsx";
import "../../styles/forms.css";
import "../../styles/my-rentals.css";
import "../../styles/products.css";
import "../../styles/product-detail.css";
import "../../styles/cart.css";
import "../../styles/payment.css";

const REFRESH_MS = 8000;

// Thẻ test công khai trong tài liệu VNPay, chỉ hiện khi sandbox
const TEST_CARD = [
  ["Ngân hàng", "NCB"],
  ["Số thẻ", "9704198526191432198"],
  ["Tên chủ thẻ", "NGUYEN VAN A"],
  ["Ngày phát hành", "07/15"],
  ["OTP", "123456"],
];

// Mỗi OrderItemDto là một bộ: gom bộ cùng sản phẩm, size, màu thành một dòng "× N"
function groupItems(items) {
  const groups = new Map();
  for (const item of items) {
    const key = `${item.productId}|${item.size}|${item.color ?? ""}`;
    const group = groups.get(key) ?? { ...item, key, quantity: 0 };
    group.quantity += 1;
    groups.set(key, group);
  }
  return [...groups.values()];
}

// key: đổi sang đơn khác thì làm lại từ đầu, không lẫn trạng thái của đơn cũ
export default function PaymentPage() {
  const { orderId } = useParams();
  return <Payment key={orderId} orderId={orderId} />;
}

function Payment({ orderId }) {
  const navigate = useNavigate();
  const { refresh: refreshCart } = useCart();
  const [order, setOrder] = useState(null);
  const [payment, setPayment] = useState(null);
  const [loadError, setLoadError] = useState(null);
  const [payError, setPayError] = useState(null);
  const [reloadKey, setReloadKey] = useState(0);
  const [redirecting, setRedirecting] = useState(false);
  const [timedOut, setTimedOut] = useState(false);
  const [reordering, setReordering] = useState(false);
  const [reorderError, setReorderError] = useState("");
  const [codOpen, setCodOpen] = useState(false);
  const [codSubmitting, setCodSubmitting] = useState(false);
  const [codError, setCodError] = useState("");
  const refreshing = useRef(false);

  const resultPath = `/payment/${orderId}/result`;
  const reload = () => setReloadKey((k) => k + 1);

  useEffect(() => {
    window.scrollTo(0, 0);
  }, []);

  useEffect(() => {
    let cancelled = false;
    setLoadError(null);
    setPayError(null);
    setPayment(null);
    (async () => {
      try {
        const loaded = await api.get(`/me/orders/${orderId}`);
        let created = null;
        let failed = null;
        try {
          created = await api.post(`/me/orders/${orderId}/payment`);
        } catch (err) {
          failed = err;
        }
        if (cancelled) return;
        if (failed?.code === "ORDER_NOT_PAYABLE") {
          navigate(resultPath, { replace: true });
          return;
        }
        setOrder(loaded);
        setPayment(created);
        setPayError(failed);
      } catch (err) {
        if (!cancelled) setLoadError(err);
      }
    })();
    return () => { cancelled = true; };
  }, [orderId, resultPath, navigate, reloadKey]);

  // Bấm Back từ trang VNPay: trình duyệt có thể khôi phục nguyên trang cũ (nút đang khóa, link có thể đã hủy)
  useEffect(() => {
    const onPageShow = (event) => {
      if (!event.persisted) return;
      setRedirecting(false);
      reload();
    };
    window.addEventListener("pageshow", onPageShow);
    return () => window.removeEventListener("pageshow", onPageShow);
  }, []);

  const refreshOrder = useCallback(async () => {
    if (refreshing.current) return; // lượt trước chưa xong
    refreshing.current = true;
    try {
      setOrder(await api.post(`/me/orders/${orderId}/payment/refresh`));
    } catch (err) {
      console.warn("Không kiểm tra được đơn, thử lại ở lượt sau:", err.message);
    } finally {
      refreshing.current = false;
    }
  }, [orderId]);

  const pending = order?.status === "PENDING_PAYMENT";
  useEffect(() => {
    if (!pending) return;
    const id = setInterval(refreshOrder, REFRESH_MS);
    return () => clearInterval(id);
  }, [pending, refreshOrder]);

  const handleExpire = async () => {
    await refreshOrder();
    setTimedOut(true);
  };

  const pay = () => {
    setRedirecting(true);
    window.location.assign(payment.checkoutUrl);
  };

  const payOnPickup = async () => {
    setCodError("");
    setCodSubmitting(true);
    try {
      await api.post(`/me/orders/${orderId}/pay-on-pickup`);
      navigate(resultPath, { replace: true });
    } catch (err) {
      setCodError(err.message);
      setCodSubmitting(false);
    }
  };

  const reorder = async () => {
    setReorderError("");
    setReordering(true);
    try {
      const { added, skipped } = await api.post(`/me/orders/${orderId}/reorder`);
      if (added > 0) {
        await refreshCart();
        const skippedText = skipped > 0 ? `, ${skipped} món không còn đặt được` : "";
        navigate("/cart", { state: { notice: `Đã thêm ${added} món vào giỏ${skippedText}` } });
        return;
      }
      setReorderError("Không thêm được món nào (hết đồ, ngày đã qua hoặc sản phẩm tạm ngừng)");
    } catch (err) {
      setReorderError(err.message);
    }
    setReordering(false);
  };

  if (loadError) {
    const notFound = loadError.status === 404;
    return (
      <main className="container cart-page">
        <div className="products-state" role="alert">
          <h2>{notFound ? "Không tìm thấy đơn thuê" : "Không tải được đơn thuê"}</h2>
          {notFound ? (
            <Link className="products-state__btn" to="/account/rentals">Về đơn thuê của tôi</Link>
          ) : (
            <>
              <p>{loadError.message}</p>
              <button type="button" className="products-state__btn" onClick={reload}>Thử lại</button>
            </>
          )}
        </div>
      </main>
    );
  }

  if (!order) {
    return (
      <main className="container cart-page">
        <h1>Thanh toán</h1>
        <p className="detail-muted">Đang tải...</p>
      </main>
    );
  }

  const cancelled = order.status === "CANCELLED";
  const expired = order.status === "EXPIRED" || (pending && timedOut);
  // Đã thanh toán (hoặc nhân viên đã thu tiền, giao đồ)
  if (!pending && !cancelled && !expired) return <Navigate to={resultPath} replace />;

  const { store } = order;
  const unavailable = payError?.code === "PAYMENT_UNAVAILABLE";

  return (
    <main className="container cart-page">
      <div className="payment-head">
        <h1>Thanh toán đơn {order.code}</h1>
        <OrderStatusBadge status={order.status} />
      </div>

      <div className="cart-group payment-group">
        <div className="cart-main">
          <section className="cart-card">
            <h2>{datesLabel(order)}</h2>
            <ul className="cart-lines">
              {groupItems(order.items).map((item) => (
                <li className="cart-line cart-line--small" key={item.key}>
                  <CartThumb item={item} />
                  <div className="cart-line__info">
                    <b className="cart-line__name">{item.productName}</b>
                    <p className="detail-muted">{variantLabel(item)} × {item.quantity}</p>
                  </div>
                </li>
              ))}
            </ul>
          </section>
          {store && (
            <section className="cart-card cart-store">
              <h2>Nơi nhận đồ</h2>
              <p><b>{store.name}</b></p>
              <p>{[store.address, store.city].filter(Boolean).join(", ")}</p>
              {store.openingHours && <p>Giờ mở cửa: {store.openingHours}</p>}
              {store.mapUrl && <a className="detail-link" href={store.mapUrl} target="_blank" rel="noreferrer">Xem bản đồ</a>}
            </section>
          )}
        </div>

        <aside className="cart-card cart-summary payment-side">
          <div className="payment-info">
            <h2>Thanh toán</h2>
            <CartMoney
              items={[{ ...order, totalAmount: payment?.amount ?? order.totalAmount }]}
              voucherCode={order.voucherCode}
              discountAmount={order.discountAmount}
              totalAmount={payment?.amount ?? order.totalAmount}
            />

            {expired && (
              <div className="payment-closed" role="status">
                <b>Hết giờ giữ đồ</b>
                <p>Đơn chưa được thanh toán kịp nên đồ không còn được giữ cho bạn.</p>
              </div>
            )}
            {cancelled && (
              <div className="payment-closed" role="status">
                <b>Đơn đã bị hủy</b>
                {order.cancelReason && <p>Lý do: {order.cancelReason}</p>}
              </div>
            )}
            {!expired && !cancelled && (
              <>
                <p className="payment-timer">
                  Còn <Countdown to={payment?.expiresAt ?? order.holdExpiresAt} onExpire={handleExpire} /> để thanh toán
                </p>
                {payError && (
                  <div className="form-alert" role="alert">
                    <p>{payError.message}</p>
                    {unavailable && <p>Bấm nút bên dưới để giữ đơn và trả tiền khi nhận đồ</p>}
                  </div>
                )}
                {payment?.sandbox && (
                  <div className="payment-sandbox">
                    <p>Môi trường thử nghiệm VNPay, không trừ tiền thật</p>
                    <details>
                      <summary>Thẻ thử nghiệm</summary>
                      <dl>
                        {TEST_CARD.map(([label, value]) => (
                          <div key={label}>
                            <dt>{label}</dt>
                            <dd>{value}</dd>
                          </div>
                        ))}
                      </dl>
                    </details>
                  </div>
                )}
              </>
            )}
            {reorderError && <p className="form-alert" role="alert">{reorderError}</p>}
          </div>

          {expired || cancelled ? (
            <div className="payment-bar">
              {/* Đồng hồ máy khách nhanh hơn server: chờ server báo hết hạn thì mới đặt lại được */}
              <button type="button" className="cart-btn" disabled={pending || reordering} onClick={reorder}>
                {reordering ? "Đang thêm vào giỏ..." : "Đặt lại"}
              </button>
            </div>
          ) : (
            <div className="payment-bar">
              {payError ? !unavailable && (
                <button type="button" className="cart-btn" onClick={reload}>Thử lại</button>
              ) : (
                <button type="button" className="cart-btn" disabled={!payment || redirecting} onClick={pay}>
                  {redirecting ? "Đang chuyển sang VNPay..." : "Thanh toán qua VNPay"}
                </button>
              )}
              {/* VNPay chưa bật (503): đây là cách duy nhất nên thành nút chính */}
              <button
                type="button"
                className={unavailable ? "cart-btn" : "cart-btn payment-cod"}
                disabled={redirecting}
                onClick={() => { setCodError(""); setCodOpen(true); }}
              >
                Thanh toán khi nhận đồ tại cửa hàng
              </button>
            </div>
          )}
          <Link className="payment-detail" to={`/account/rentals/${order.id}`}>Xem chi tiết đơn</Link>
        </aside>
      </div>

      <Modal
        open={codOpen && !expired && !cancelled}
        title="Thanh toán khi nhận đồ"
        onClose={() => !codSubmitting && setCodOpen(false)}
        footer={
          <>
            <button type="button" className="rental-btn" disabled={codSubmitting} onClick={() => setCodOpen(false)}>
              Đóng
            </button>
            <button
              type="button"
              className="rental-btn rental-btn--primary"
              disabled={codSubmitting}
              onClick={payOnPickup}
            >
              {codSubmitting ? "Đang xác nhận..." : "Xác nhận"}
            </button>
          </>
        }
      >
        <p>
          Đơn được giữ tới ngày nhận, trả <strong>{formatVND(order.totalAmount)}</strong> khi nhận đồ tại{" "}
          <strong>{store?.name ?? "cửa hàng"}</strong>.
        </p>
        {codError && <div className="form-alert" role="alert" style={{ marginTop: 10 }}>{codError}</div>}
      </Modal>
    </main>
  );
}
