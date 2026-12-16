import { useCallback, useEffect, useState } from "react";
import { Link, useLocation, useNavigate, useParams, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import { useAuth } from "../../auth/AuthContext.jsx";
import { useCart } from "../../cart/CartContext.jsx";
import Icon from "../../components/Icon.jsx";
import ProductCard from "../../components/ProductCard.jsx";
import DateRangePicker from "../../components/rental/DateRangePicker.jsx";
import ProductGallery from "../../components/rental/ProductGallery.jsx";
import VariantPicker from "../../components/rental/VariantPicker.jsx";
import { formatPolicyValue } from "../../utils/catalog.js";
import { addDays, formatDateShort, monthGrid, todayVN } from "../../utils/dates.js";
import { formatVND } from "../../utils/format.js";
import { toQuery } from "../../utils/query.js";
import "../../styles/products.css";
import "../../styles/product-detail.css";

const MAX_QUANTITY = 5;
const POLICY_CODES = ["FREE_CANCEL_HOURS", "CANCEL_FEE_PERCENT", "DEPOSIT_REFUND_DAYS"];

// Ngày trên URL do người dùng sửa được: sai dạng hoặc không có thật (31/02) thì bỏ
const readDate = (s) => (/^[1-9]\d{3}-\d{2}-\d{2}$/.test(s ?? "") && addDays(s, 0) === s ? s : null);

// shortcut: chỉ sản phẩm này có trang mới, bỏ điều kiện trong ProductDetailPage khi mở cho mọi sản phẩm
const READY_SLUG = "vest-nam-6-cuc-dang-om";

// key: đổi sản phẩm thì dựng lại trang từ đầu
export default function ProductDetailPage() {
  const { slug } = useParams();
  if (slug === READY_SLUG) return <ProductDetail key={slug} slug={slug} />;
  return (
    <main className="container flow-page">
      <Link className="flow-link" to="/products">← Quay lại danh sách</Link>
      <h1>{slug}</h1>
      <p>Trang chi tiết sản phẩm đang được làm (Iter2)</p>
    </main>
  );
}

function ProductDetail({ slug }) {
  const path = `/products/${encodeURIComponent(slug)}`;
  const [product, setProduct] = useState(null);
  const [error, setError] = useState(null);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    window.scrollTo(0, 0);
  }, []);

  useEffect(() => {
    let cancelled = false;
    setError(null);
    api.get(path)
      .then((data) => { if (!cancelled) setProduct(data); })
      .catch((err) => { if (!cancelled) setError(err); });
    return () => { cancelled = true; };
  }, [path, reloadKey]);

  if (error) {
    const missing = error.status === 404;
    return (
      <main className="container products-page detail-page">
        <div className="products-state">
          <h2>{missing ? "Không tìm thấy sản phẩm" : "Không tải được sản phẩm"}</h2>
          {!missing && <p>{error.message}</p>}
          {missing ? (
            <Link className="products-state__btn" to="/products">Xem tất cả sản phẩm</Link>
          ) : (
            <button type="button" className="products-state__btn" onClick={() => setReloadKey((k) => k + 1)}>Thử lại</button>
          )}
        </div>
      </main>
    );
  }
  if (!product) {
    return <main className="container products-page detail-page"><p className="detail-muted">Đang tải sản phẩm...</p></main>;
  }

  const { category } = product;
  return (
    <main className="container products-page detail-page">
      <nav className="detail-breadcrumb" aria-label="Breadcrumb">
        <Link to="/">Trang chủ</Link> › <Link to={`/products${toQuery({ category: category.slug })}`}>{category.name}</Link> ›{" "}
        <span aria-current="page">{product.name}</span>
      </nav>

      <div className="detail-layout">
        <ProductGallery media={product.media} name={product.name} />
        <div className="detail-info">
          <h1>{product.name}</h1>
          <p className="detail-muted"><b>{product.rentCount}</b> lượt thuê</p>
          <p className="detail-price">{formatVND(product.pricePerDay)}<small> / ngày</small></p>
          <div className="detail-row">
            <span className="detail-row__label">Tiền cọc</span>
            <span>{formatVND(product.depositAmount)} mỗi bộ</span>
          </div>
          {product.occasions.length > 0 && (
            <div className="detail-row">
              <span className="detail-row__label">Dịp</span>
              <div className="detail-chips">
                {product.occasions.map((o) => (
                  <Link key={o.id} to={`/products${toQuery({ occasion: o.slug })}`}>{o.name}</Link>
                ))}
              </div>
            </div>
          )}
          {product.variants.length > 0 ? (
            <RentalForm product={product} path={path} />
          ) : (
            <p className="detail-soldout">Tạm hết đồ</p>
          )}
        </div>
      </div>

      {product.description && (
        <section className="detail-section">
          <h2>Mô tả</h2>
          <p className="detail-description">{product.description}</p>
        </section>
      )}
      <Policies />
      <SimilarProducts product={product} />
    </main>
  );
}

// Chọn size, màu, số lượng, ngày (nằm trên URL) → báo giá → thêm giỏ / thuê ngay
function RentalForm({ product, path }) {
  const { variants } = product;
  const { user } = useAuth();
  const { refresh } = useCart();
  const navigate = useNavigate();
  const location = useLocation();
  const [params, setParams] = useSearchParams();

  // Chỉ có một lựa chọn thì chọn sẵn
  const sizes = new Set(variants.map((v) => v.size));
  const size = sizes.has(params.get("size")) ? params.get("size") : sizes.size === 1 ? variants[0].size : null;
  const ofSize = variants.filter((v) => v.size === size);
  const variant = ofSize.length === 1 ? ofSize[0] : ofSize.find((v) => (v.color ?? "") === (params.get("color") ?? "")) ?? null;
  const maxQuantity = variant ? Math.min(MAX_QUANTITY, variant.itemCount) : 1;
  const quantity = Math.min(Math.max(parseInt(params.get("qty"), 10) || 1, 1), maxQuantity);
  const start = readDate(params.get("start"));
  const urlEnd = readDate(params.get("end"));
  const end = start && urlEnd >= start ? urlEnd : null;

  const update = (patch) => setParams((prev) => {
    const next = new URLSearchParams(prev);
    for (const [key, value] of Object.entries(patch)) {
      if (value == null) next.delete(key);
      else next.set(key, value);
    }
    return next;
  }, { replace: true });

  // ---- Lịch trống: gộp các tháng đã tải của cùng một biến thể ----
  const variantQuery = variant && toQuery({ size: variant.size, color: variant.color });
  const [month, setMonth] = useState(() => (start ?? todayVN()).slice(0, 7).split("-").map(Number));
  const [calendar, setCalendar] = useState(null); // { variantQuery, days, firstStartDate, ... }
  const [calendarError, setCalendarError] = useState(null);
  const [calendarReload, setCalendarReload] = useState(0);
  const onMonthChange = useCallback((y, m) => {
    setMonth((prev) => (prev[0] === y && prev[1] === m ? prev : [y, m]));
  }, []);

  useEffect(() => {
    if (!variantQuery) return;
    let cancelled = false;
    setCalendarError(null);
    const [y, m] = month;
    const shown = [...monthGrid(y, m), ...(m === 12 ? monthGrid(y + 1, 1) : monthGrid(y, m + 1))].flat().filter(Boolean);
    api.get(`${path}/calendar${variantQuery}&from=${shown[0]}&to=${shown.at(-1)}`)
      .then((data) => {
        if (cancelled) return;
        setCalendar((prev) => ({
          ...data,
          variantQuery,
          days: prev?.variantQuery === variantQuery ? [...prev.days, ...data.days] : data.days,
        }));
      })
      .catch((err) => { if (!cancelled) setCalendarError(err); });
    return () => { cancelled = true; };
  }, [path, variantQuery, month, calendarReload]);

  // ---- Báo giá ----
  const quoteQuery = variantQuery && start && end
    ? `${variantQuery}&startDate=${start}&endDate=${end}&quantity=${quantity}` : null;
  const [quote, setQuote] = useState(null); // { query, data | error }

  useEffect(() => {
    if (!quoteQuery) return;
    let cancelled = false;
    api.get(`${path}/quote${quoteQuery}`)
      .then((data) => { if (!cancelled) setQuote({ query: quoteQuery, data }); })
      .catch((error) => { if (!cancelled) setQuote({ query: quoteQuery, error }); });
    return () => { cancelled = true; };
  }, [path, quoteQuery]);

  // Báo giá của lựa chọn cũ thì không hiện
  const { data: price, error: quoteError } = quote?.query === quoteQuery ? quote : {};

  // ---- Giỏ ----
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState(null); // { text, error }
  const isStaff = user != null && user.role !== "CUSTOMER";

  useEffect(() => setMessage(null), [quoteQuery]);

  const rent = async (checkout) => {
    if (!user) {
      navigate(`/login?redirect=${encodeURIComponent(location.pathname + location.search)}`);
      return;
    }
    setBusy(true);
    setMessage(null);
    try {
      const item = { productId: product.id, size: variant.size, color: variant.color, startDate: start, endDate: end };
      // POST cộng dồn vào dòng trùng. Thuê ngay phải ra đúng số bộ đang hiện, nên dòng đã có thì sửa số lượng
      const existing = checkout
        && (await api.get("/me/cart")).items.find((line) => Object.keys(item).every((key) => line[key] === item[key]));
      const line = existing
        ? await api.patch(`/me/cart/${existing.id}`, { quantity })
        : await api.post("/me/cart", { ...item, quantity });
      refresh();
      if (checkout) {
        navigate(`/checkout?items=${line.id}`);
        return;
      }
      setMessage({ text: "Đã thêm vào giỏ thuê" });
    } catch (err) {
      setMessage({ text: err.message, error: true });
    }
    setBusy(false);
  };

  let hint = null;
  if (!variant) hint = size ? "Chọn màu để xem lịch trống" : "Chọn size để xem lịch trống";
  else if (!start) hint = "Chọn ngày nhận đồ";
  else if (!end) hint = `Nhận ${formatDateShort(start)}. Chọn ngày trả đồ (bấm lại ngày nhận nếu thuê 1 ngày)`;
  else if (!price && !quoteError) hint = "Đang tính giá...";

  const disabled = isStaff || busy || !price?.available;

  return (
    <>
      <VariantPicker
        variants={variants}
        size={size}
        variant={variant}
        quantity={quantity}
        maxQuantity={maxQuantity}
        onSize={(value) => update({ size: value, color: null, qty: null })}
        onColor={(value) => update({ size, color: value, qty: null })}
        onQuantity={(value) => update({ qty: value })}
      />

      {calendarError && (
        <p className="detail-error" role="alert">
          Không tải được lịch trống: {calendarError.message}{" "}
          <button type="button" onClick={() => setCalendarReload((k) => k + 1)}>Thử lại</button>
        </p>
      )}
      {variant && calendar?.variantQuery === variantQuery && (
        <div className="detail-row detail-row--stack">
          <span className="detail-row__label">Ngày thuê</span>
          <DateRangePicker
            days={calendar.days}
            firstStartDate={calendar.firstStartDate}
            lastStartDate={calendar.lastStartDate}
            minDays={calendar.minDays}
            maxDays={calendar.maxDays}
            quantity={quantity}
            start={start}
            end={end}
            onChange={update}
            onMonthChange={onMonthChange}
          />
        </div>
      )}

      <div aria-live="polite">
        {hint && <p className="detail-muted">{hint}</p>}
        {quoteError && <p className="detail-error">{quoteError.message}</p>}
        {price && !price.available && (
          <p className="detail-error">
            {price.freeCount > 0 ? `Chỉ còn ${price.freeCount} bộ trống trong khoảng này` : "Hết đồ trong khoảng này, vui lòng chọn ngày khác"}
          </p>
        )}
        {price && (
          <dl className="detail-quote">
            <dt>{formatVND(price.pricePerDay)} × {price.rentalDays} ngày × {price.quantity} bộ</dt>
            <dd>{formatVND(price.rentalFee)}</dd>
            <dt>Tiền cọc (hoàn lại sau khi trả đồ)</dt>
            <dd>{formatVND(price.depositAmount)}</dd>
            <dt>Nhận {formatDateShort(start)} – Trả {formatDateShort(end)}</dt>
            <dd />
          </dl>
        )}
      </div>

      {message && <p className={message.error ? "detail-error" : "detail-success"} role="status">{message.text}</p>}
      {isStaff && <p className="detail-muted">Dùng tài khoản khách hàng để thuê</p>}

      <div className="detail-actions">
        <div className="detail-total">
          <small>Tổng cộng</small>
          <b>{price ? formatVND(price.totalAmount) : "—"}</b>
        </div>
        <button type="button" className="detail-btn" disabled={disabled} onClick={() => rent(false)}>
          <Icon name="i-cart" size={20} />
          Thêm vào giỏ thuê
        </button>
        <button type="button" className="detail-btn detail-btn--primary" disabled={disabled} onClick={() => rent(true)}>Thuê ngay</button>
      </div>
    </>
  );
}

// Hai khối phụ: API lỗi thì ẩn, trang vẫn dùng được
function Policies() {
  const [policies, setPolicies] = useState([]);
  useEffect(() => {
    let cancelled = false;
    api.get("/policies")
      .then((data) => { if (!cancelled) setPolicies(data.filter((p) => POLICY_CODES.includes(p.code))); })
      .catch(console.warn);
    return () => { cancelled = true; };
  }, []);

  if (policies.length === 0) return null;
  return (
    <section className="detail-section">
      <h2>Chính sách thuê</h2>
      <ul className="detail-policies">
        {policies.map((p) => <li key={p.code}>{p.name}: <b>{formatPolicyValue(p)}</b></li>)}
      </ul>
      <Link className="detail-link" to="/policy">Xem đầy đủ chính sách</Link>
    </section>
  );
}

function SimilarProducts({ product }) {
  const [items, setItems] = useState([]);
  useEffect(() => {
    let cancelled = false;
    api.get(`/products/search${toQuery({ category: product.category.slug, limit: 5 })}`)
      .then((data) => { if (!cancelled) setItems(data.items.filter((p) => p.id !== product.id).slice(0, 4)); })
      .catch(console.warn);
    return () => { cancelled = true; };
  }, [product]);

  if (items.length === 0) return null;
  return (
    <section className="detail-section">
      <h2>Sản phẩm tương tự</h2>
      <div className="grid-4 products-grid">
        {items.map((p) => <ProductCard key={p.id} product={p} />)}
      </div>
    </section>
  );
}
