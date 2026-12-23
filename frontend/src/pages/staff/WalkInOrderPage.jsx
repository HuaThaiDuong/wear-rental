import { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { api } from "../../api/client.js";
import PaymentFields, { EMPTY_PAYMENT, paymentBody } from "../../components/staff/PaymentFields.jsx";
import { ITEM_STATUS, SIZES } from "../../utils/catalog.js";
import { addDays, formatDate, formatDateShort, rentalDays, todayVN } from "../../utils/dates.js";
import { formatVND } from "../../utils/format.js";
import { toQuery } from "../../utils/query.js";
import { normalizePhone, validateEmail, validateFullName, validatePhone } from "../../utils/validators.js";
import "../../styles/forms.css";
import "../../styles/my-rentals.css";
import "../../styles/staff-order-ops.css";
import "../../styles/walk-in.css";

const MAX_LINES = 10;
const MAX_QUANTITY = 5;

const sizeLabel = (size) => SIZES.find((s) => s.value === size)?.label ?? size;
const variantLabel = (v) => [sizeLabel(v.size), v.color].filter(Boolean).join(" · ");

// Cùng quy tắc với backend (RentalDates.validateWalkIn): nhận từ hôm nay, không xét giờ chốt của khách đặt online.
// policy thiếu số nào thì bỏ qua điều kiện đó, backend kiểm lại
function dateProblem(start, end, today, policy) {
  if (!start || !end) return "Vui lòng chọn ngày nhận và ngày trả";
  if (start < today) return `Ngày nhận sớm nhất là ${formatDate(today)}`;
  if (end < start) return "Ngày trả phải bằng hoặc sau ngày nhận";
  const { BOOKING_WINDOW_DAYS: window, MIN_RENTAL_DAYS: min = 1, MAX_RENTAL_DAYS: max = Infinity } = policy;
  if (window != null && start > addDays(today, window)) {
    return `Ngày nhận muộn nhất là ${formatDate(addDays(today, window))}`;
  }
  const days = rentalDays(start, end);
  if (days < min || days > max) return `Thời gian thuê từ ${min} đến ${max} ngày`;
  return "";
}

// Tham số gọi quote của một dòng; cũng là khóa để biết quote đang giữ có đúng lựa chọn hiện tại không
const quoteQuery = (line, start, end) =>
  toQuery({ size: line.variant.size, color: line.variant.color, startDate: start, endDate: end, quantity: line.quantity });

export default function WalkInOrderPage() {
  const navigate = useNavigate();
  const today = todayVN();
  const [policy, setPolicy] = useState({});
  const [start, setStart] = useState(today);
  const [end, setEnd] = useState(() => addDays(today, 1));
  // { id, product (ProductDetailDto), variant, quantity, itemIds, quote }
  const [lines, setLines] = useState([]);
  const nextId = useRef(1);
  // account: khách chọn từ gợi ý (WalkInCustomerDto) hoặc null
  const [customer, setCustomer] = useState({ account: null, name: "", phone: "", email: "" });
  const [payment, setPayment] = useState(EMPTY_PAYMENT);
  const [note, setNote] = useState("");
  const [pickupNow, setPickupNow] = useState(false);
  const [identityChecked, setIdentityChecked] = useState(false);
  const [tried, setTried] = useState(false); // đã bấm tạo ít nhất một lần thì mới hiện lỗi ở các ô
  const [submitError, setSubmitError] = useState("");
  const [sending, setSending] = useState(false);
  const locked = useRef(false); // khóa ngay trong lần bấm đầu, không chờ render: bấm đúp không tạo hai đơn
  const [reloadKey, setReloadKey] = useState(0); // tăng để hỏi lại số bộ trống

  useEffect(() => {
    let cancelled = false;
    api.get("/policies")
      .then((data) => { if (!cancelled) setPolicy(Object.fromEntries(data.map((p) => [p.code, p.value]))); })
      .catch(console.warn);
    return () => { cancelled = true; };
  }, []);

  const datesError = dateProblem(start, end, today, policy);
  const days = datesError ? 0 : rentalDays(start, end);
  const canPickupNow = start === today;

  const updateLine = (id, patch) => setLines((prev) => prev.map((l) => (l.id === id ? { ...l, ...patch } : l)));
  // Đổi ngày thì bộ đã chọn có thể không còn trống: chọn lại mã tem
  const clearItems = () => setLines((prev) => prev.map((l) => ({ ...l, itemIds: [] })));

  const changeStart = (value) => {
    // Giữ nguyên số ngày thuê khi dời ngày nhận
    if (value) setEnd(addDays(value, start && end >= start ? rentalDays(start, end) - 1 : 1));
    setStart(value);
    setPickupNow(false);
    setIdentityChecked(false);
    clearItems();
  };

  const addProduct = (product) => {
    const used = lines.filter((l) => l.product.id === product.id).map((l) => variantLabel(l.variant));
    const variant = product.variants.find((v) => !used.includes(variantLabel(v)));
    if (!product.variants.length) return `${product.name} không còn bộ nào cho thuê được`;
    if (!variant) return "Mọi size và màu của sản phẩm này đã có trong đơn, hãy tăng số lượng";
    setLines((prev) => [...prev, { id: nextId.current++, product, variant, quantity: 1, itemIds: [], quote: null }]);
    return "";
  };

  const money = lines.map((l) => {
    const quote = l.quote?.key === quoteQuery(l, start, end) ? l.quote.data : null;
    return {
      rental: quote?.rentalFee ?? l.product.pricePerDay * days * l.quantity,
      deposit: quote?.depositAmount ?? l.product.depositAmount * l.quantity,
    };
  });
  const rentalTotal = money.reduce((sum, m) => sum + m.rental, 0);
  const depositTotal = money.reduce((sum, m) => sum + m.deposit, 0);
  const total = rentalTotal + depositTotal;

  const problems = {
    dates: datesError,
    items: lines.length ? "" : "Chọn ít nhất 1 món",
    itemIds: lines.some((l) => l.itemIds.length && l.itemIds.length !== l.quantity)
      ? "Có món chưa chọn đủ mã tem: chọn đủ số bộ hoặc bỏ chọn để hệ thống tự chọn"
      : "",
    phone: validatePhone(customer.phone),
    name: validateFullName(customer.name),
    email: customer.email.trim() ? validateEmail(customer.email) : "",
    identity: canPickupNow && pickupNow && !identityChecked ? "Vui lòng kiểm tra giấy tờ của khách" : "",
  };
  const shown = tried ? problems : {};

  const submit = async () => {
    if (locked.current) return;
    setTried(true);
    setSubmitError("");
    if (Object.values(problems).some(Boolean)) return;
    locked.current = true;
    setSending(true);
    const handOver = canPickupNow && pickupNow;
    try {
      const order = await api.post("/staff/walk-in-orders", {
        customer: {
          userId: customer.account?.userId ?? null,
          name: customer.name.trim(),
          phone: normalizePhone(customer.phone),
          email: customer.email.trim() || null,
        },
        startDate: start,
        endDate: end,
        items: lines.map((l) => ({
          productId: l.product.id,
          size: l.variant.size,
          color: l.variant.color,
          quantity: l.quantity,
          itemIds: l.itemIds.length ? l.itemIds : null,
        })),
        payment: paymentBody(payment),
        pickupNow: handOver,
        identityChecked: handOver && identityChecked,
        note: note.trim() || null,
      });
      navigate(`/staff/orders/${order.id}`, { replace: true }); // vẫn khóa tới khi rời trang
    } catch (err) {
      setSubmitError(
        err.code === "NETWORK_ERROR"
          ? `${err.message}. Đơn có thể đã được tạo, hãy xem trang Đơn thuê trước khi bấm lại`
          : err.message,
      );
      setReloadKey((k) => k + 1);
      locked.current = false;
      setSending(false);
    }
  };

  return (
    <>
      <div className="ph">
        <h1>Tạo đơn tại quầy</h1>
      </div>
      {/* Không dùng <form>: Enter ở ô tìm sản phẩm không được tạo đơn */}
      <fieldset className="wi-grid" disabled={sending}>
        <div className="wi-main">
          <section className="card">
            <div className="cardh"><h2>Ngày thuê</h2></div>
            <div className="card__body">
              <div className="wi-fields">
                <label>
                  Ngày nhận
                  <input
                    className="inp"
                    type="date"
                    min={today}
                    max={policy.BOOKING_WINDOW_DAYS != null ? addDays(today, policy.BOOKING_WINDOW_DAYS) : undefined}
                    value={start}
                    aria-invalid={Boolean(datesError)}
                    onChange={(e) => changeStart(e.target.value)}
                  />
                </label>
                <label>
                  Ngày trả
                  <input
                    className="inp"
                    type="date"
                    min={start || today}
                    value={end}
                    aria-invalid={Boolean(datesError)}
                    onChange={(e) => {
                      setEnd(e.target.value);
                      clearItems();
                    }}
                  />
                </label>
              </div>
              {datesError
                ? <p className="field-error" role="alert">{datesError}</p>
                : <p className="wi-muted">{days} ngày, tính cả ngày nhận và ngày trả</p>}
            </div>
          </section>

          <section className="card">
            <div className="cardh"><h2>Món thuê ({lines.length})</h2></div>
            <div className="card__body wi-stack">
              <ProductSearch full={lines.length >= MAX_LINES} onAdd={addProduct} />
              {lines.map((line) => (
                <WalkInLine
                  key={line.id}
                  line={line}
                  used={lines
                    .filter((l) => l.id !== line.id && l.product.id === line.product.id)
                    .map((l) => variantLabel(l.variant))}
                  start={start}
                  end={end}
                  validDates={!datesError}
                  isToday={canPickupNow}
                  reloadKey={reloadKey}
                  onChange={(patch) => updateLine(line.id, patch)}
                  onRemove={() => setLines((prev) => prev.filter((l) => l.id !== line.id))}
                />
              ))}
              {shown.items && <p className="field-error">{shown.items}</p>}
            </div>
          </section>

          <CustomerCard customer={customer} errors={shown} onChange={(patch) => setCustomer((c) => ({ ...c, ...patch }))} />
        </div>

        <aside className="card wi-summary">
          <div className="cardh"><h2>Thu tiền</h2></div>
          <div className="card__body wi-stack ops-fieldset">
            <dl className="ops-money">
              <dt>Tiền thuê{days > 0 && ` (${days} ngày)`}</dt>
              <dd>{days ? formatVND(rentalTotal) : "—"}</dd>
              <dt>Tiền cọc</dt>
              <dd>{formatVND(depositTotal)}</dd>
              <dt className="ops-money__total">Phải thu</dt>
              <dd className="ops-money__total">{days ? formatVND(total) : "—"}</dd>
            </dl>
            <PaymentFields id="walk-in" label="Hình thức thu" value={payment} onChange={setPayment} />

            {canPickupNow && (
              <div className="ops-box">
                <label className="ops-check">
                  <input
                    type="checkbox"
                    checked={pickupNow}
                    onChange={(e) => {
                      setPickupNow(e.target.checked);
                      setIdentityChecked(false);
                    }}
                  />
                  Giao đồ ngay
                </label>
                {pickupNow && (
                  <label className="ops-check">
                    <input type="checkbox" checked={identityChecked} onChange={(e) => setIdentityChecked(e.target.checked)} />
                    Đã kiểm tra giấy tờ
                  </label>
                )}
                {shown.identity && <span className="field-error">{shown.identity}</span>}
              </div>
            )}

            <div className="rental-modal-field">
              <label htmlFor="walk-in-note">Ghi chú (không bắt buộc)</label>
              <textarea id="walk-in-note" maxLength={500} value={note} onChange={(e) => setNote(e.target.value)} />
            </div>

            {Object.values(shown).some(Boolean) && (
              <div className="form-alert" role="alert">
                {Object.values(shown).filter(Boolean).map((message) => <p key={message}>{message}</p>)}
              </div>
            )}
            {submitError && <div className="form-alert" role="alert">{submitError}</div>}
            <button type="button" className="rental-btn rental-btn--primary" onClick={submit}>
              {sending
                ? "Đang tạo đơn..."
                : `Thu ${days && lines.length ? formatVND(total) : "tiền"}, tạo đơn${canPickupNow && pickupNow ? " và giao đồ" : ""}`}
            </button>
          </div>
        </aside>
      </fieldset>
    </>
  );
}

// onAdd(ProductDetailDto) trả câu lỗi, "" nếu thêm được
function ProductSearch({ full, onAdd }) {
  const [text, setText] = useState("");
  const [results, setResults] = useState(null); // null = chưa tìm
  const [adding, setAdding] = useState(false);
  const [error, setError] = useState("");
  const q = text.trim();

  useEffect(() => {
    setResults(null);
    setError("");
    if (!q) return;
    let cancelled = false;
    const timer = setTimeout(() => {
      api.get(`/products/search${toQuery({ q, limit: 8 })}`)
        .then((data) => { if (!cancelled) setResults(data.items); })
        .catch((err) => { if (!cancelled) setError(err.message); });
    }, 300);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [q]);

  const add = async (slug) => {
    if (adding) return;
    setError("");
    setAdding(true);
    try {
      const problem = onAdd(await api.get(`/products/${encodeURIComponent(slug)}`));
      if (problem) setError(problem);
      else setText("");
    } catch (err) {
      setError(err.message);
    } finally {
      setAdding(false);
    }
  };

  if (full) return <p className="wi-muted">Mỗi đơn tối đa {MAX_LINES} món</p>;
  return (
    <div className="wi-search">
      <input
        className="inp"
        type="search"
        aria-label="Tìm sản phẩm để thêm vào đơn"
        placeholder="Tìm sản phẩm để thêm vào đơn..."
        maxLength={100}
        autoComplete="off"
        value={text}
        onChange={(e) => setText(e.target.value)}
      />
      {error && <p className="field-error" role="alert">{error}</p>}
      {results?.length === 0 && <p className="wi-muted">Không có sản phẩm nào tên “{q}”</p>}
      {results?.length > 0 && (
        <ul className="wi-results">
          {results.map((p) => (
            <li key={p.id}>
              <button type="button" disabled={adding} onClick={() => add(p.slug)}>
                {p.image ? <img className="wi-thumb" src={p.image} alt="" /> : <span className="wi-thumb" />}
                <span className="wi-results__text">
                  <b>{p.name}</b>
                  <small>{formatVND(p.price)}/ngày · {p.availability}</small>
                </span>
                <span className="wi-results__add">Thêm</span>
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

// used: các biến thể của cùng sản phẩm đã nằm ở dòng khác, không cho chọn trùng
function WalkInLine({ line, used, start, end, validDates, isToday, reloadKey, onChange, onRemove }) {
  const { product, variant, quantity, itemIds } = line;
  const [picking, setPicking] = useState(false);
  const image = product.media.find((m) => m.type === "IMAGE")?.url;
  const query = validDates ? quoteQuery(line, start, end) : null;
  const quote = query && line.quote?.key === query ? line.quote : null;

  useEffect(() => {
    if (!query) return;
    let cancelled = false;
    api.get(`/products/${encodeURIComponent(product.slug)}/quote${query}`)
      .then((data) => { if (!cancelled) onChange({ quote: { key: query, data } }); })
      .catch((err) => {
        if (cancelled) return;
        // quote theo luật ngày của khách (sau 18h không nhận trong ngày). Ngày ở đây đã kiểm nên lỗi này không áp dụng
        // cho đơn tại quầy: ẩn số bộ trống, backend quyết định lúc tạo đơn
        onChange({ quote: { key: query, error: err.code === "INVALID_DATES" ? "" : err.message } });
      });
    return () => { cancelled = true; };
  }, [product.slug, query, reloadKey]);

  const free = quote?.data?.freeCount;
  return (
    <div className="wi-line">
      <div className="wi-line__head">
        {image ? <img className="wi-thumb" src={image} alt="" /> : <span className="wi-thumb" />}
        <div className="wi-line__name">
          <b>{product.name}</b>
          <small>{formatVND(product.pricePerDay)}/ngày · cọc {formatVND(product.depositAmount)}</small>
        </div>
        <button type="button" className="btn sm" aria-label={`Bỏ ${product.name}`} onClick={onRemove}>Bỏ</button>
      </div>
      <div className="wi-fields">
        <label>
          Size, màu
          <select
            className="inp"
            value={product.variants.indexOf(variant)}
            onChange={(e) => {
              const next = product.variants[e.target.value];
              onChange({ variant: next, quantity: Math.min(quantity, next.itemCount), itemIds: [] });
            }}
          >
            {product.variants.map((v, i) => (
              <option key={variantLabel(v)} value={i} disabled={used.includes(variantLabel(v))}>
                {variantLabel(v)} ({v.itemCount} bộ)
              </option>
            ))}
          </select>
        </label>
        <label>
          Số lượng
          <select
            className="inp"
            value={quantity}
            onChange={(e) => {
              const next = Number(e.target.value);
              onChange({ quantity: next, itemIds: itemIds.slice(0, next) });
            }}
          >
            {Array.from({ length: Math.min(MAX_QUANTITY, variant.itemCount) }, (_, i) => i + 1).map((n) => (
              <option key={n} value={n}>{n}</option>
            ))}
          </select>
        </label>
      </div>
      {free != null && (
        <p className={free < quantity ? "field-error" : "wi-muted"}>
          {free === 0 ? "Không còn bộ nào trống trong những ngày này" : `Còn ${free} bộ trống trong những ngày này`}
        </p>
      )}
      {quote?.error && <p className="field-error">{quote.error}</p>}
      <button
        type="button"
        className="btn sm wi-line__pick"
        aria-expanded={picking}
        onClick={() => {
          if (picking) onChange({ itemIds: [] });
          setPicking(!picking);
        }}
      >
        {picking ? "Để hệ thống tự chọn bộ" : "Chọn mã tem"}
      </button>
      {picking && validDates && (
        <ItemPicker line={line} start={start} end={end} isToday={isToday} reloadKey={reloadKey} onChange={onChange} />
      )}
    </div>
  );
}

function ItemPicker({ line, start, end, isToday, reloadKey, onChange }) {
  const { product, variant, quantity, itemIds } = line;
  const [items, setItems] = useState(null); // null = đang tải
  const [error, setError] = useState("");

  useEffect(() => {
    let cancelled = false;
    setItems(null);
    setError("");
    // Nhận hôm nay thì bộ phải đang ở cửa hàng. limit=100 là mức tối đa của API (mặc định chỉ 20)
    const status = isToday ? "AVAILABLE" : "AVAILABLE,CLEANING,RENTED";
    api.get(`/staff/items${toQuery({ productId: product.id, size: variant.size, status, limit: 100 })}`)
      .then((data) => {
        // API không lọc theo màu
        if (!cancelled) setItems(data.items.filter((i) => (i.color || "") === (variant.color || "")));
      })
      .catch((err) => { if (!cancelled) setError(err.message); });
    return () => { cancelled = true; };
  }, [product.id, variant, isToday, reloadKey]);

  if (error) return <p className="field-error" role="alert">{error}</p>;
  if (!items) return <p className="wi-muted">Đang tải mã tem...</p>;
  if (!items.length) return <p className="wi-muted">Không có bộ nào {isToday ? "sẵn sàng để giao hôm nay" : "cho thuê được"}</p>;
  return (
    <div className="ops-options ops-fieldset" role="group" aria-label={`Mã tem của ${product.name}`}>
      {items.map((i) => {
        // booking là lịch giữ gần nhất của bộ; lịch xa hơn thì backend kiểm khi tạo đơn
        const busy = i.booking && i.booking.startDate <= end && i.booking.endDate >= start;
        return (
          <label key={i.id}>
            <input
              type="checkbox"
              disabled={Boolean(busy)}
              checked={itemIds.includes(i.id)}
              // Chọn quá số lượng thì bỏ bộ chọn sớm nhất
              onChange={(e) => onChange({
                itemIds: e.target.checked ? [...itemIds, i.id].slice(-quantity) : itemIds.filter((id) => id !== i.id),
              })}
            />
            <span>{i.code}</span>
            <small>
              {busy
                ? `Đã giữ ${formatDateShort(i.booking.startDate)} – ${formatDateShort(i.booking.endDate)}`
                : ITEM_STATUS[i.status] ?? i.status}
            </small>
          </label>
        );
      })}
    </div>
  );
}

function CustomerCard({ customer, errors, onChange }) {
  const [matches, setMatches] = useState([]);
  const digits = customer.phone.replace(/\D/g, "");
  const { account } = customer;

  useEffect(() => {
    setMatches([]);
    if (account || digits.length < 4) return;
    let cancelled = false;
    const timer = setTimeout(() => {
      api.get(`/staff/walk-in/customers?phone=${digits}`)
        .then((data) => { if (!cancelled) setMatches(data); })
        .catch(console.warn); // chỉ là gợi ý, vẫn nhập tay được
    }, 300);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [digits, account]);

  const field = (name) => ({
    className: "inp",
    value: customer[name],
    "aria-invalid": Boolean(errors[name]),
    onChange: (e) => onChange({ [name]: e.target.value }),
  });

  return (
    <section className="card">
      <div className="cardh"><h2>Khách hàng</h2></div>
      <div className="card__body wi-stack">
        {account && (
          <div className="wi-account">
            <span>Gắn với tài khoản <b>{account.fullName}</b> · {account.phone}</span>
            <button type="button" className="btn sm" onClick={() => onChange({ account: null })}>Bỏ chọn</button>
          </div>
        )}
        <div className="wi-fields">
          <label>
            Số điện thoại
            <input type="tel" autoComplete="off" maxLength={20} {...field("phone")} />
            {errors.phone && <span className="field-error">{errors.phone}</span>}
          </label>
          <label>
            Họ tên
            <input type="text" autoComplete="off" maxLength={100} {...field("name")} />
            {errors.name && <span className="field-error">{errors.name}</span>}
          </label>
          <label>
            Email (không bắt buộc)
            <input type="email" autoComplete="off" maxLength={255} {...field("email")} />
            {errors.email && <span className="field-error">{errors.email}</span>}
          </label>
        </div>
        {matches.length > 0 && (
          <ul className="wi-results" aria-label="Khách có số điện thoại này">
            {matches.map((m) => (
              <li key={m.userId}>
                <button
                  type="button"
                  onClick={() => onChange({ account: m, name: m.fullName ?? "", phone: m.phone ?? "", email: m.email ?? "" })}
                >
                  <span className="wi-results__text">
                    <b>{m.fullName}</b>
                    <small>{m.phone} · {m.email}</small>
                  </span>
                  <span className="wi-results__add">Chọn</span>
                </button>
              </li>
            ))}
          </ul>
        )}
        <p className="wi-muted">Số điện thoại trùng một tài khoản khách thì khách cũng thấy đơn này trong “Đơn thuê của tôi”.</p>
      </div>
    </section>
  );
}
