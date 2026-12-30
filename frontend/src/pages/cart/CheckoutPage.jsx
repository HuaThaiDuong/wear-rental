import { useEffect, useState } from "react";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import { useAuth } from "../../auth/AuthContext.jsx";
import { useCart } from "../../cart/CartContext.jsx";
import { cartProblemLabel } from "../../utils/orders.js";
import { normalizePhone, validateFullName, validatePhone } from "../../utils/validators.js";
import VoucherBox from "../../components/VoucherBox.jsx";
import { CartMoney, CartThumb, datesLabel, variantLabel } from "./CartPage.jsx";
import "../../styles/forms.css";
import "../../styles/products.css";
import "../../styles/product-detail.css";
import "../../styles/cart.css";

// Cùng quy tắc với backend (contract 11)
const VALIDATE = {
  customerName: validateFullName,
  customerPhone: validatePhone,
  note: (value) => (value.trim().length > 500 ? "Ghi chú tối đa 500 ký tự" : ""),
};

// Lỗi phải quay về giỏ mới sửa được. NOT_FOUND: món không còn trong giỏ (vd đã đặt ở tab khác)
const BACK_TO_CART = ["ITEMS_UNAVAILABLE", "PRODUCT_UNAVAILABLE", "DATES_MISMATCH", "INVALID_DATES", "NOT_FOUND"];

// Lý do không đặt được các dòng đã chọn; null nếu đặt được
function blocker(ids, lines) {
  if (ids.length === 0) return "Chọn ít nhất 1 món để đặt";
  if (lines.length < ids.length) return "Có món không còn trong giỏ thuê";
  if (lines.some((i) => i.startDate !== lines[0].startDate || i.endDate !== lines[0].endDate)) {
    return "Các món trong một đơn phải cùng ngày nhận và ngày trả";
  }
  const broken = lines.find((i) => i.problem);
  return broken ? `${broken.productName}: ${cartProblemLabel(broken)}` : null;
}

export default function CheckoutPage() {
  const [params] = useSearchParams();
  const [cart, setCart] = useState(null);
  const [error, setError] = useState(null);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    window.scrollTo(0, 0);
  }, []);

  useEffect(() => {
    let cancelled = false;
    setError(null);
    api.get("/me/cart")
      .then((data) => { if (!cancelled) setCart(data.items); })
      .catch((err) => { if (!cancelled) setError(err); });
    return () => { cancelled = true; };
  }, [reloadKey]);

  const ids = [...new Set((params.get("items") ?? "").split(",").filter(Boolean))];
  const lines = (cart ?? []).filter((i) => ids.includes(String(i.id)));
  const blocked = cart && blocker(ids, lines);

  return (
    <main className="container cart-page">
      <h1>Xác nhận đặt thuê</h1>
      {error ? (
        <div className="products-state">
          <h2>Không tải được giỏ thuê</h2>
          <p>{error.message}</p>
          <button type="button" className="products-state__btn" onClick={() => setReloadKey((k) => k + 1)}>Thử lại</button>
        </div>
      ) : !cart ? (
        <p className="detail-muted">Đang tải...</p>
      ) : blocked ? (
        <div className="products-state" role="alert">
          <h2>Chưa đặt thuê được</h2>
          <p>{blocked}</p>
          <Link className="products-state__btn" to="/cart">Về giỏ thuê</Link>
        </div>
      ) : (
        <CheckoutForm lines={lines} />
      )}
    </main>
  );
}

function CheckoutForm({ lines }) {
  const { user } = useAuth();
  const { refresh } = useCart();
  const navigate = useNavigate();
  const [values, setValues] = useState({ customerName: user.fullName ?? "", customerPhone: user.phone ?? "", note: "" });
  const [errors, setErrors] = useState({});
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState(null);
  const [appliedQuote, setAppliedQuote] = useState(null);
  const [voucherError, setVoucherError] = useState("");
  const cartItemIds = lines.map((i) => i.id);
  const cartItemIdsKey = cartItemIds.join(",");

  useEffect(() => {
    setAppliedQuote(null);
    setVoucherError("");
  }, [cartItemIdsKey]);

  const field = (name) => ({
    id: `checkout-${name}`,
    name,
    value: values[name],
    "aria-invalid": Boolean(errors[name]),
    "aria-describedby": errors[name] ? `checkout-${name}-error` : undefined,
    onChange: ({ target: { value } }) => {
      setValues((prev) => ({ ...prev, [name]: value }));
      if (errors[name]) setErrors((prev) => ({ ...prev, [name]: VALIDATE[name](value) }));
    },
  });
  const fieldError = (name) =>
    errors[name] && <span className="field-error" id={`checkout-${name}-error`}>{errors[name]}</span>;

  const submit = async (event) => {
    event.preventDefault();
    if (submitting) return;
    const found = Object.fromEntries(Object.keys(VALIDATE).map((name) => [name, VALIDATE[name](values[name])]));
    setErrors(found);
    setSubmitError(null);
    setVoucherError("");
    const firstInvalid = Object.keys(found).find((name) => found[name]);
    if (firstInvalid) {
      event.currentTarget.elements[firstInvalid].focus(); // trên điện thoại ô lỗi nằm ngoài màn hình
      return;
    }
    setSubmitting(true);
    try {
      const order = await api.post("/me/orders", {
        cartItemIds,
        customerName: values.customerName.trim(),
        customerPhone: normalizePhone(values.customerPhone),
        note: values.note.trim() || null,
        ...(appliedQuote ? { voucherCode: appliedQuote.code } : {}),
      });
      refresh();
      navigate(`/payment/${order.id}`, { replace: true });
    } catch (err) {
      if (err?.code?.startsWith("VOUCHER_")) {
        setAppliedQuote(null);
        setSubmitError(null);
        setVoucherError(err.message);
      } else {
        setSubmitError(err);
      }
      setSubmitting(false);
    }
  };

  return (
    <form className="cart-group" noValidate onSubmit={submit}>
      <div className="cart-main">
        <section className="cart-card">
          <h2>Người nhận đồ</h2>
          <div className="cart-field">
            <label htmlFor="checkout-customerName">Họ tên</label>
            <input type="text" autoComplete="name" required {...field("customerName")} />
            {fieldError("customerName")}
          </div>
          <div className="cart-field">
            <label htmlFor="checkout-customerPhone">Số điện thoại</label>
            <input type="tel" autoComplete="tel" required {...field("customerPhone")} />
            {fieldError("customerPhone")}
          </div>
          <div className="cart-field">
            <label htmlFor="checkout-note">Ghi chú (không bắt buộc)</label>
            <textarea rows={3} {...field("note")} />
            {fieldError("note")}
          </div>
        </section>
        <PickupStore />
      </div>

      <aside className="cart-card cart-summary">
        <h2>{datesLabel(lines[0])}</h2>
        <ul className="cart-lines">
          {lines.map((item) => (
            <li className="cart-line cart-line--small" key={item.id}>
              <CartThumb item={item} />
              <div className="cart-line__info">
                <b className="cart-line__name">{item.productName}</b>
                <p className="detail-muted">{variantLabel(item)} × {item.quantity}</p>
              </div>
            </li>
          ))}
        </ul>
        <VoucherBox
          cartItemIds={cartItemIds}
          applied={appliedQuote}
          error={voucherError}
          setError={setVoucherError}
          onApply={(quote) => {
            if (quote.rentalFee - quote.discountAmount + quote.depositAmount !== quote.totalAmount) {
              console.warn("VoucherQuote totalAmount mismatch", quote);
            }
            setAppliedQuote(quote);
            setVoucherError("");
          }}
          onRemove={() => {
            setAppliedQuote(null);
            setVoucherError("");
          }}
        />
        <CartMoney
          items={lines}
          voucherCode={appliedQuote?.code ?? null}
          discountAmount={appliedQuote?.discountAmount ?? 0}
          totalAmount={appliedQuote?.totalAmount ?? null}
        />
        <Policies />
        {submitError && (
          <div className="form-alert" role="alert">
            <p>{submitError.message}</p>
            {BACK_TO_CART.includes(submitError.code) && <Link className="cart-link" to="/cart">Về giỏ thuê</Link>}
            {submitError.code === "TOO_MANY_PENDING" && (
              <Link className="cart-link" to="/account/rentals?tab=pending">Xem đơn chờ thanh toán</Link>
            )}
          </div>
        )}
        <button type="submit" className="cart-btn" disabled={submitting}>
          {submitting ? "Đang đặt..." : "Xác nhận đặt thuê"}
        </button>
      </aside>
    </form>
  );
}

// Đơn online nhận ở cửa hàng đầu tiên (contract 7.1 bước 7)
function PickupStore() {
  const [store, setStore] = useState(null);
  const [error, setError] = useState(null);

  useEffect(() => {
    let cancelled = false;
    api.get("/stores")
      .then((data) => { if (!cancelled) setStore(data[0] ?? null); })
      .catch((err) => { if (!cancelled) setError(err); });
    return () => { cancelled = true; };
  }, []);

  if (!store && !error) return null;
  return (
    <section className="cart-card cart-store">
      <h2>Nơi nhận đồ</h2>
      {error ? (
        <p className="detail-error">Không tải được thông tin cửa hàng: {error.message}</p>
      ) : (
        <>
          <p><b>{store.name}</b></p>
          <p>{[store.address, store.city].filter(Boolean).join(", ")}</p>
          {store.openingHours && <p>Giờ mở cửa: {store.openingHours}</p>}
          {store.mapUrl && <a className="detail-link" href={store.mapUrl} target="_blank" rel="noreferrer">Xem bản đồ</a>}
        </>
      )}
    </section>
  );
}

// API lỗi hoặc thiếu số thì ẩn, không chặn việc đặt
function Policies() {
  const [policy, setPolicy] = useState({});

  useEffect(() => {
    let cancelled = false;
    api.get("/policies")
      .then((data) => { if (!cancelled) setPolicy(Object.fromEntries(data.map((p) => [p.code, p.value]))); })
      .catch(console.warn);
    return () => { cancelled = true; };
  }, []);

  const { CHECKOUT_HOLD_MINUTES: hold, FREE_CANCEL_HOURS: free, CANCEL_FEE_PERCENT: fee } = policy;
  if (hold == null || free == null || fee == null) return null;
  return (
    <div className="cart-policies">
      <p>Đồ được giữ {hold} phút để bạn thanh toán</p>
      <p>Hủy miễn phí trước {free} giờ so với ngày nhận, sau đó phí {fee}% tiền thuê</p>
      <Link className="detail-link" to="/policy">Xem đầy đủ chính sách</Link>
    </div>
  );
}
