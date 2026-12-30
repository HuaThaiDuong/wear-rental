import { useCallback, useEffect, useRef, useState } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { api } from "../../api/client.js";
import { useCart } from "../../cart/CartContext.jsx";
import Icon from "../../components/Icon.jsx";
import { SIZES } from "../../utils/catalog.js";
import { formatDateShort } from "../../utils/dates.js";
import { formatVND } from "../../utils/format.js";
import { cartProblemLabel } from "../../utils/orders.js";
import { toQuery } from "../../utils/query.js";
import "../../styles/forms.css";
import "../../styles/products.css";
import "../../styles/product-detail.css";
import "../../styles/cart.css";

const MAX_QUANTITY = 5;

// ---- Dùng chung với CheckoutPage ----

// "Nhận 20/12 – Trả 22/12 · 3 ngày"
export const datesLabel = ({ startDate, endDate, rentalDays }) =>
  `Nhận ${formatDateShort(startDate)} – Trả ${formatDateShort(endDate)} · ${rentalDays} ngày`;

// "Size M · Đen", "Free size"
export const variantLabel = ({ size, color }) =>
  [size === "FREE" ? SIZES.find((s) => s.value === size).label : `Size ${size}`, color].filter(Boolean).join(" · ");

export function CartThumb({ item }) {
  return (
    <span className="cart-thumb">
      {item.thumbnailUrl ? <img src={item.thumbnailUrl} alt="" loading="lazy" /> : <Icon name="i-hanger" size={24} />}
    </span>
  );
}

export function CartMoney({ items, voucherCode = null, discountAmount = 0, totalAmount = null }) {
  const raw = (key) => items.reduce((total, item) => total + item[key], 0);
  const sum = (key) => formatVND(raw(key));
  const finalTotal = totalAmount != null ? totalAmount : raw("totalAmount");
  return (
    <dl className="cart-money">
      <dt>Tiền thuê</dt>
      <dd>{sum("rentalFee")}</dd>
      {discountAmount > 0 && (
        <>
          <dt className="cart-money__discount">Giảm giá ({voucherCode})</dt>
          <dd className="cart-money__discount">−{formatVND(discountAmount)}</dd>
        </>
      )}
      <dt>Tiền cọc <small>(hoàn lại sau khi trả đồ)</small></dt>
      <dd>{sum("depositAmount")}</dd>
      <dt className="is-total">Tổng</dt>
      <dd className="is-total">{formatVND(finalTotal)}</dd>
    </dl>
  );
}

// ---- Trang /cart ----

export default function CartPage() {
  const { refresh } = useCart();
  const navigate = useNavigate();
  const location = useLocation();
  const [notice] = useState(location.state?.notice); // từ nút "Đặt lại" ở trang chi tiết đơn
  const [items, setItems] = useState(null);
  const [loadError, setLoadError] = useState(null);
  const [busyIds, setBusyIds] = useState([]);
  const [lineError, setLineError] = useState(null); // lỗi của thao tác gần nhất: { id, productName, message }
  const seq = useRef(0); // bỏ kết quả của lần tải cũ

  const load = useCallback(async () => {
    const mine = ++seq.current;
    try {
      const data = await api.get("/me/cart");
      if (mine !== seq.current) return;
      setItems(data.items);
      setLoadError(null);
    } catch (err) {
      if (mine === seq.current) setLoadError(err);
    }
  }, []);

  useEffect(() => {
    window.scrollTo(0, 0);
    load();
    return () => { seq.current++; };
  }, [load]);

  // Xóa state để F5 không hiện lại thông báo (bản sao đã nằm trong useState ở trên)
  useEffect(() => {
    if (location.state?.notice) navigate(".", { replace: true, state: null });
  }, [location.state, navigate]);

  // request: PATCH trả về dòng mới, DELETE trả về null
  const change = async (item, request) => {
    setBusyIds((ids) => [...ids, item.id]);
    setLineError(null);
    try {
      const updated = await request();
      setItems((list) => (updated
        ? list.map((i) => (i.id === item.id ? updated : i))
        : list.filter((i) => i.id !== item.id)));
    } catch (err) {
      setLineError({ id: item.id, productName: item.productName, message: err.message });
    }
    setBusyIds((ids) => ids.filter((id) => id !== item.id));
    load();
    refresh();
  };

  if (!items) {
    return (
      <main className="container cart-page">
        <h1>Giỏ thuê</h1>
        {loadError ? (
          <div className="products-state">
            <h2>Không tải được giỏ thuê</h2>
            <p>{loadError.message}</p>
            <button type="button" className="products-state__btn" onClick={load}>Thử lại</button>
          </div>
        ) : (
          <p className="detail-muted">Đang tải giỏ thuê...</p>
        )}
      </main>
    );
  }

  // API đã xếp theo ngày nhận, ngày trả nên các nhóm giữ nguyên thứ tự
  const groups = new Map();
  for (const item of items) {
    const key = `${item.startDate}/${item.endDate}`;
    groups.set(key, [...(groups.get(key) ?? []), item]);
  }
  // Dòng bị lỗi không còn trong giỏ (vd đã xóa ở tab khác) thì báo ở đầu trang
  const lostLine = lineError && !items.some((i) => i.id === lineError.id);

  return (
    <main className="container cart-page">
      <h1>Giỏ thuê</h1>
      {notice && <div className="form-info" role="status">{notice}</div>}
      {lostLine && <div className="form-alert" role="alert">{lineError.productName}: {lineError.message}</div>}
      {loadError && (
        <div className="form-alert" role="alert">
          Không tải lại được giỏ thuê: {loadError.message}{" "}
          <button type="button" className="cart-link" onClick={load}>Thử lại</button>
        </div>
      )}

      {items.length === 0 ? (
        <div className="products-state">
          <h2>Giỏ thuê đang trống</h2>
          <Link className="products-state__btn" to="/products">Xem trang phục</Link>
        </div>
      ) : (
        [...groups].map(([key, lines]) => {
          const broken = lines.some((i) => i.problem);
          const busy = lines.some((i) => busyIds.includes(i.id));
          return (
            <section className="cart-group" key={key} aria-label={datesLabel(lines[0])}>
              <div className="cart-card">
                <h2>{datesLabel(lines[0])}</h2>
                <ul className="cart-lines">
                  {lines.map((item) => (
                    <CartLine
                      key={item.id}
                      item={item}
                      busy={busyIds.includes(item.id)}
                      error={lineError?.id === item.id ? lineError.message : null}
                      onQuantity={(quantity) => change(item, () => api.patch(`/me/cart/${item.id}`, { quantity }))}
                      onRemove={() => change(item, () => api.del(`/me/cart/${item.id}`))}
                    />
                  ))}
                </ul>
              </div>
              <aside className="cart-card cart-summary">
                <CartMoney items={lines} />
                <button
                  type="button"
                  className="cart-btn"
                  disabled={broken || busy}
                  onClick={() => navigate(`/checkout?items=${lines.map((i) => i.id).join(",")}`)}
                >
                  Đặt thuê nhóm này
                </button>
                {broken && <p className="detail-error">Sửa hoặc xóa món bị lỗi để đặt</p>}
              </aside>
            </section>
          );
        })
      )}
    </main>
  );
}

function CartLine({ item, busy, error, onQuantity, onRemove }) {
  const { quantity, problem } = item;
  const problemLabel = cartProblemLabel(item);
  // Sản phẩm ẩn hoặc ngày hết hiệu lực thì API từ chối mọi số lượng, chỉ còn cách xóa
  const fixable = !problem || problem === "NOT_ENOUGH_ITEMS";
  // Vượt số bộ trống thì giảm thẳng về số còn trống: giảm từng bộ sẽ bị API từ chối
  const less = problem ? Math.min(quantity - 1, item.freeCount) : quantity - 1;
  const link = `/products/${encodeURIComponent(item.productSlug)}${toQuery({
    size: item.size, color: item.color, start: item.startDate, end: item.endDate, qty: quantity,
  })}`;

  return (
    <li className="cart-line" aria-busy={busy}>
      <CartThumb item={item} />
      <div className="cart-line__info">
        <Link className="cart-line__name" to={link}>{item.productName}</Link>
        <p className="detail-muted">{variantLabel(item)} · {formatVND(item.pricePerDay)}/ngày</p>
        {problemLabel && <p className="cart-problem">{problemLabel}</p>}
      </div>
      <div className="cart-line__actions">
        <div className="picker__stepper" role="group" aria-label={`Số lượng ${item.productName}`}>
          <button type="button" aria-label="Giảm" disabled={busy || !fixable || less < 1} onClick={() => onQuantity(less)}>−</button>
          <span className="picker__qty" aria-live="polite">{quantity}</span>
          <button type="button" aria-label="Tăng" disabled={busy || Boolean(problem) || quantity >= MAX_QUANTITY} onClick={() => onQuantity(quantity + 1)}>+</button>
        </div>
        <button type="button" className="cart-link" aria-label={`Xóa ${item.productName}`} disabled={busy} onClick={onRemove}>Xóa</button>
      </div>
      <div className="cart-line__price">
        <b>{formatVND(item.totalAmount)}</b>
        <small>Thuê {formatVND(item.rentalFee)}</small>
        <small>Cọc {formatVND(item.depositAmount)}</small>
      </div>
      {error && <p className="detail-error cart-line__error" role="alert">{error}</p>}
    </li>
  );
}
