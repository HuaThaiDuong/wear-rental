import { useCallback, useEffect, useRef, useState } from "react";
import { Link, useLocation, useNavigate, useParams, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import { useAuth } from "../../auth/AuthContext.jsx";
import { useCart } from "../../cart/CartContext.jsx";
import { useChatWidget } from "../../chat/ChatWidgetContext.jsx";
import Icon from "../../components/Icon.jsx";
import ProductCard from "../../components/ProductCard.jsx";
import ProductReviews from "../../components/reviews/ProductReviews.jsx";
import DateRangePicker from "../../components/rental/DateRangePicker.jsx";
import ProductGallery from "../../components/rental/ProductGallery.jsx";
import SizeChart from "../../components/rental/SizeChart.jsx";
import VariantPicker from "../../components/rental/VariantPicker.jsx";
import { formatPolicyValue } from "../../utils/catalog.js";
import { addDays, formatDate, formatDateShort, monthGrid, readDate, rentalDays, todayVN } from "../../utils/dates.js";
import { formatVND } from "../../utils/format.js";
import { toQuery } from "../../utils/query.js";
import "../../styles/products.css";
import "../../styles/product-detail.css";
import "../../styles/fitting.css";

const MAX_QUANTITY = 5;
// shortcut: bảng size là ảnh thứ 14 của vest, nhận theo tên file; thêm trường sizeChart vào API khi nhiều sản phẩm có bảng size
const isSizeChart = (m) => m.url.endsWith("/vest-nam-6-cuc-dang-om-14.webp");
const POLICY_CODES = ["FREE_CANCEL_HOURS", "CANCEL_FEE_PERCENT", "DEPOSIT_REFUND_DAYS"];

// key: đổi sản phẩm thì dựng lại trang từ đầu
export default function ProductDetailPage() {
  const { slug } = useParams();
  return <ProductDetail key={slug} slug={slug} />;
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
        <ProductGallery media={product.media.filter((m) => !isSizeChart(m))} name={product.name} />
        <div className="detail-info">
          <h1>{product.name}</h1>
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
            <RentalForm product={product} path={path} sizeChart={<SizeChart categorySlug={category.slug} imageUrl={product.media.find(isSizeChart)?.url} />} />
          ) : (
            <p className="detail-soldout">Tạm hết đồ</p>
          )}
          <ChatButton product={product} path={path} />
        </div>
      </div>

      {product.description && (
        <section className="detail-section">
          <h2>Mô tả</h2>
          <p className="detail-description">{product.description}</p>
        </section>
      )}
      <ProductReviews key={product.slug} slug={product.slug} />
      <Policies />
      <SimilarProducts product={product} />
    </main>
  );
}

// Mở khung chat với sản phẩm này nằm sẵn trên ô nhập. Chưa đăng nhập thì đăng nhập rồi về lại đây (?chat=1)
function ChatButton({ product, path }) {
  const { user } = useAuth();
  const { openChat } = useChatWidget();
  const navigate = useNavigate();
  const [params, setParams] = useSearchParams();
  const openRequested = params.get("chat") === "1";

  const askAboutProduct = () => openChat({
    id: product.id,
    name: product.name,
    thumbnailUrl: product.media.find((m) => m.type === "IMAGE")?.url,
    pricePerDay: product.pricePerDay,
  });

  useEffect(() => {
    if (!openRequested || !user) return;
    if (user.role === "CUSTOMER") askAboutProduct();
    setParams((prev) => {
      const next = new URLSearchParams(prev);
      next.delete("chat");
      return next;
    }, { replace: true });
  }, [openRequested, user]);

  if (user && user.role !== "CUSTOMER") return null;

  const onClick = () => {
    if (user) {
      askAboutProduct();
      return;
    }
    const back = new URLSearchParams(params);
    back.set("chat", "1");
    navigate(`/login?redirect=${encodeURIComponent(`${path}?${back}`)}`);
  };

  return (
    <button type="button" className="detail-chat-link" onClick={onClick}>
      <Icon name="i-message" size={18} />
      Chat với cửa hàng
    </button>
  );
}

// Chọn size, màu, số lượng, ngày (nằm trên URL) → báo giá → thêm giỏ / thuê ngay
function RentalForm({ product, path, sizeChart }) {
  const { variants } = product;
  const { user } = useAuth();
  const { refresh } = useCart();
  const navigate = useNavigate();
  const location = useLocation();
  const [params, setParams] = useSearchParams();

  // Chỉ có một size thì chọn sẵn. Màu thì khách luôn phải tự bấm (trừ biến thể không có màu)
  const sizes = new Set(variants.map((v) => v.size));
  const size = sizes.has(params.get("size")) ? params.get("size") : sizes.size === 1 ? variants[0].size : null;
  const ofSize = variants.filter((v) => v.size === size);
  const variant = ofSize.find((v) => (v.color ?? "") === (params.get("color") ?? "")) ?? null;
  // Chưa chọn biến thể vẫn cho chọn số lượng, chọn xong thì tự giới hạn theo số bộ của biến thể
  const maxQuantity = variant ? Math.min(MAX_QUANTITY, variant.itemCount) : MAX_QUANTITY;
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
        sizeChart={sizeChart}
        onSize={(value) => update({ size: value, color: null })}
        onColor={(value) => update({ size, color: value })}
        onQuantity={(value) => update({ qty: value })}
      />

      {calendarError && (
        <p className="detail-error" role="alert">
          Không tải được lịch trống: {calendarError.message}{" "}
          <button type="button" onClick={() => setCalendarReload((k) => k + 1)}>Thử lại</button>
        </p>
      )}
      <div className="detail-row detail-row--stack">
        <span className="detail-row__label">Ngày thuê</span>
        {variant && calendar?.variantQuery === variantQuery ? (
          <RentalDatesField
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
        ) : (
          <RentalDatesField start={start} end={end} disabled />
        )}
      </div>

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
      {!isStaff && (
        <Link
          className="detail-fitting-btn"
          to={`/fitting?product=${encodeURIComponent(product.slug)}${size ? `&size=${encodeURIComponent(size)}` : ""}`}
        >
          <Icon name="i-calendar" size={18} />
          Đặt lịch thử
        </Link>
      )}
    </>
  );
}

// Ô "Ngày nhận | Ngày trả" kiểu Airbnb: bấm vào mở lịch trong hộp nổi, chọn xong ngày trả thì tự đóng.
// Nhận đúng props của DateRangePicker. disabled: chưa có lịch (chưa chọn size/màu) thì chỉ hiện ô mờ.
function RentalDatesField({ start, end, onChange, disabled, ...calendar }) {
  const [open, setOpen] = useState(false);
  const boxRef = useRef(null);
  const triggerRef = useRef(null);

  useEffect(() => {
    if (!open) return;
    const onDown = (e) => {
      if (!boxRef.current.contains(e.target)) setOpen(false);
    };
    const onKey = (e) => {
      if (e.key !== "Escape") return;
      setOpen(false);
      triggerRef.current.focus();
    };
    document.addEventListener("mousedown", onDown);
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("mousedown", onDown);
      document.removeEventListener("keydown", onKey);
    };
  }, [open]);

  const pick = (next) => {
    onChange(next);
    if (next.end) setOpen(false);
  };
  const days = start && end ? rentalDays(start, end) : 0;
  const pickingEnd = start && !end;
  const value = (date) => (date ? formatDate(date) : "Thêm ngày");

  return (
    <div className="dates-field" ref={boxRef}>
      <button type="button" className="dates-field__box" ref={triggerRef} aria-expanded={open} disabled={disabled} onClick={() => setOpen(true)}>
        <span className="dates-field__input"><small>Ngày nhận</small>{value(start)}</span>
        <span className="dates-field__input"><small>Ngày trả</small>{value(end)}</span>
      </button>

      {open && (
        <div className="dates-pop" role="dialog" aria-label="Chọn ngày thuê">
          <div className="dates-pop__head">
            <div>
              <h3>{days ? `${days} ngày` : pickingEnd ? "Chọn ngày trả đồ" : "Chọn ngày nhận đồ"}</h3>
              <p>
                {days ? `${formatDate(start)} – ${formatDate(end)}`
                  : pickingEnd ? `Trả muộn nhất ${formatDateShort(addDays(start, calendar.maxDays - 1))} · bấm lại ngày nhận nếu chỉ thuê 1 ngày`
                  : `Thuê từ ${calendar.minDays} đến ${calendar.maxDays} ngày`}
              </p>
            </div>
            <div className="dates-field__box">
              <div className={`dates-field__input${pickingEnd ? "" : " is-active"}`}>
                <small>Ngày nhận</small>{value(start)}
                {start && <button type="button" aria-label="Xóa ngày nhận" onClick={() => onChange({ start: null, end: null })}>×</button>}
              </div>
              <div className={`dates-field__input${pickingEnd ? " is-active" : ""}`}>
                <small>Ngày trả</small>{value(end)}
                {end && <button type="button" aria-label="Xóa ngày trả" onClick={() => onChange({ start, end: null })}>×</button>}
              </div>
            </div>
          </div>
          <DateRangePicker {...calendar} start={start} end={end} onChange={pick}>
            <button type="button" className="dates-pop__close" onClick={() => setOpen(false)}>Đóng</button>
          </DateRangePicker>
        </div>
      )}
    </div>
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

// Một hàng cuộn ngang, mũi tên ẩn ở hai đầu
function SimilarProducts({ product }) {
  const [items, setItems] = useState([]);
  const [edge, setEdge] = useState({ start: true, end: true });
  const trackRef = useRef(null);

  useEffect(() => {
    let cancelled = false;
    api.get(`/products/search${toQuery({ category: product.category.slug, limit: 13 })}`)
      .then((data) => { if (!cancelled) setItems(data.items.filter((p) => p.id !== product.id).slice(0, 12)); })
      .catch(console.warn);
    return () => { cancelled = true; };
  }, [product]);

  const updateEdge = () => {
    const t = trackRef.current;
    setEdge({ start: t.scrollLeft <= 0, end: t.scrollLeft + t.clientWidth >= t.scrollWidth - 1 });
  };
  useEffect(() => {
    if (items.length > 0) updateEdge();
  }, [items]);

  const scroll = (dir) => trackRef.current.scrollBy({ left: dir * trackRef.current.clientWidth, behavior: "smooth" });

  if (items.length === 0) return null;
  return (
    <section className="detail-section">
      <h2>Sản phẩm tương tự</h2>
      <div className="similar">
        {!edge.start && (
          <button type="button" className="similar__arrow" aria-label="Sản phẩm trước" onClick={() => scroll(-1)}>‹</button>
        )}
        <div className="products-grid similar__track" ref={trackRef} onScroll={updateEdge}>
          {items.map((p) => <ProductCard key={p.id} product={p} />)}
        </div>
        {!edge.end && (
          <button type="button" className="similar__arrow similar__arrow--next" aria-label="Sản phẩm sau" onClick={() => scroll(1)}>›</button>
        )}
      </div>
    </section>
  );
}
