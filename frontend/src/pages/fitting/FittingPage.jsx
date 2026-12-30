import { useEffect, useMemo, useState } from "react";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import { useAuth } from "../../auth/AuthContext.jsx";
import { addDays, formatDateShort } from "../../utils/dates.js";
import { toQuery } from "../../utils/query.js";
import { normalizePhone, validateFullName, validatePhone } from "../../utils/validators.js";
import "../../styles/flows.css";
import "../../styles/my-rentals.css";
import "../../styles/fitting.css";

const WEEKDAY_VI = ["CN", "T2", "T3", "T4", "T5", "T6", "T7"];
const DEFAULT_MAX_ITEMS = 5;

function weekdayShort(iso) {
  const [y, m, d] = iso.split("-").map(Number);
  return WEEKDAY_VI[new Date(Date.UTC(y, m - 1, d)).getUTCDay()];
}

function buildDateRange(minDate, maxDate) {
  if (!minDate || !maxDate || minDate > maxDate) return [];
  const out = [];
  let cur = minDate;
  while (cur <= maxDate && out.length < 60) {
    out.push(cur);
    cur = addDays(cur, 1);
  }
  return out;
}

function productThumbnail(product) {
  const list = product?.media ?? [];
  return list.find((m) => m.type === "IMAGE")?.url || list[0]?.url || "";
}

function uniqueSizes(product) {
  const set = new Set();
  for (const v of product?.variants ?? []) {
    if (v.size) set.add(v.size);
  }
  return Array.from(set);
}

export default function FittingPage() {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const { user } = useAuth();

  const initialSlug = searchParams.get("product") || "";
  const initialSize = searchParams.get("size") || "";

  // Sản phẩm đã chọn: [{ productId, slug, name, thumbnailUrl, sizes, size }]
  const [items, setItems] = useState([]);
  const [initProductError, setInitProductError] = useState("");

  // Tìm thêm sản phẩm
  const [searchText, setSearchText] = useState("");
  const [searchResults, setSearchResults] = useState(null);
  const [searching, setSearching] = useState(false);
  const [addingSlug, setAddingSlug] = useState("");

  // Ngày & khung giờ
  const [slotsData, setSlotsData] = useState(null);
  const [selectedDate, setSelectedDate] = useState("");
  const [selectedHour, setSelectedHour] = useState(null);
  const [slotsLoading, setSlotsLoading] = useState(true);
  const [slotsError, setSlotsError] = useState("");
  const [slotsReloadKey, setSlotsReloadKey] = useState(0);

  // Thông tin khách
  const [customerName, setCustomerName] = useState(() => user?.fullName ?? "");
  const [customerPhone, setCustomerPhone] = useState(() => user?.phone ?? "");
  const [note, setNote] = useState("");
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState("");

  const maxItems = slotsData?.maxItems ?? DEFAULT_MAX_ITEMS;

  // Nạp ?product=... ban đầu
  useEffect(() => {
    if (!initialSlug) return;
    let ignore = false;
    setInitProductError("");
    api
      .get(`/products/${encodeURIComponent(initialSlug)}`)
      .then((product) => {
        if (ignore) return;
        const sizes = uniqueSizes(product);
        const pickedSize = initialSize && sizes.includes(initialSize) ? initialSize : null;
        setItems((prev) => {
          if (prev.some((x) => x.productId === product.id)) return prev;
          return [
            ...prev,
            {
              productId: product.id,
              slug: product.slug,
              name: product.name,
              thumbnailUrl: productThumbnail(product),
              sizes,
              size: pickedSize,
            },
          ];
        });
      })
      .catch((err) => {
        if (!ignore) setInitProductError(err?.message || "Không tải được sản phẩm đã chọn");
      });
    return () => {
      ignore = true;
    };
  }, [initialSlug, initialSize]);

  // Nạp khung giờ (lần đầu không truyền date để lấy minDate/maxDate, sau đó theo selectedDate)
  useEffect(() => {
    let ignore = false;
    setSlotsLoading(true);
    setSlotsError("");
    const query = selectedDate ? toQuery({ date: selectedDate }) : "";
    api
      .get(`/me/fittings/slots${query}`)
      .then((res) => {
        if (ignore) return;
        setSlotsData(res);
        if (!selectedDate && res?.date) {
          setSelectedDate(res.date);
        }
      })
      .catch((err) => {
        if (!ignore) setSlotsError(err?.message || "Không tải được khung giờ thử đồ");
      })
      .finally(() => {
        if (!ignore) setSlotsLoading(false);
      });
    return () => {
      ignore = true;
    };
  }, [selectedDate, slotsReloadKey]);

  // Tìm sản phẩm với debounce 300ms
  useEffect(() => {
    const trimmed = searchText.trim();
    if (trimmed.length < 2 || items.length >= maxItems) {
      setSearchResults(null);
      setSearching(false);
      return;
    }
    let ignore = false;
    setSearching(true);
    const timer = setTimeout(() => {
      api
        .get(`/products/search${toQuery({ q: trimmed, limit: 5 })}`)
        .then((res) => {
          if (!ignore) setSearchResults(res?.items ?? []);
        })
        .catch(() => {
          if (!ignore) setSearchResults([]);
        })
        .finally(() => {
          if (!ignore) setSearching(false);
        });
    }, 300);
    return () => {
      ignore = true;
      clearTimeout(timer);
    };
  }, [searchText, items.length, maxItems]);

  const dateList = useMemo(
    () => buildDateRange(slotsData?.minDate, slotsData?.maxDate),
    [slotsData?.minDate, slotsData?.maxDate],
  );

  async function addProductBySlug(slug) {
    if (items.length >= maxItems || addingSlug) return;
    setAddingSlug(slug);
    setSubmitError("");
    try {
      const product = await api.get(`/products/${encodeURIComponent(slug)}`);
      const sizes = uniqueSizes(product);
      setItems((prev) => {
        if (prev.length >= maxItems || prev.some((x) => x.productId === product.id)) return prev;
        return [
          ...prev,
          {
            productId: product.id,
            slug: product.slug,
            name: product.name,
            thumbnailUrl: productThumbnail(product),
            sizes,
            size: null,
          },
        ];
      });
      setSearchText("");
      setSearchResults(null);
      setFieldErrors((prev) => ({ ...prev, items: "" }));
    } catch (err) {
      setSubmitError(err?.message || "Không thêm được sản phẩm");
    } finally {
      setAddingSlug("");
    }
  }

  function removeItem(productId) {
    setItems((prev) => prev.filter((x) => x.productId !== productId));
  }

  function updateItemSize(productId, sizeValue) {
    setItems((prev) =>
      prev.map((x) => (x.productId === productId ? { ...x, size: sizeValue || null } : x)),
    );
  }

  function handleSelectDate(day) {
    if (day === selectedDate) return;
    setSelectedDate(day);
    setSelectedHour(null);
    setFieldErrors((prev) => ({ ...prev, slot: "" }));
  }

  async function handleSubmit(event) {
    event.preventDefault();
    if (submitting) return;

    const nextErrors = {
      items: items.length === 0 ? "Chọn ít nhất 1 sản phẩm để thử" : "",
      slot: !selectedDate || selectedHour == null ? "Vui lòng chọn ngày và khung giờ thử" : "",
      customerName: validateFullName(customerName),
      customerPhone: validatePhone(customerPhone),
      note: note.trim().length > 500 ? "Ghi chú tối đa 500 ký tự" : "",
    };
    setFieldErrors(nextErrors);
    setSubmitError("");
    if (Object.values(nextErrors).some(Boolean)) return;

    setSubmitting(true);
    try {
      await api.post("/me/fittings", {
        date: selectedDate,
        hour: selectedHour,
        customerName: customerName.trim(),
        customerPhone: normalizePhone(customerPhone),
        note: note.trim() || null,
        items: items.map((i) => ({ productId: i.productId, size: i.size || null })),
      });
      navigate("/account/fittings", { state: { flash: "Đã đặt lịch thử" } });
    } catch (err) {
      const message = err?.message || "Không đặt được lịch thử";
      setSubmitError(message);
      if (err?.code === "SLOT_FULL" || err?.code === "INVALID_SLOT") {
        setSelectedHour(null);
        setSlotsReloadKey((k) => k + 1);
      }
      setSubmitting(false);
    }
  }

  return (
    <main className="container flow-page">
      <form className="fit-wrap" noValidate onSubmit={handleSubmit}>
        <div className="flow-heading fit-head">
          <div>
            <span className="flow-kicker">THỬ ĐỒ TẠI CỬA HÀNG</span>
            <h1>Đặt lịch thử đồ</h1>
          </div>
          <Link className="rental-btn" to="/account/fittings">
            Lịch thử của tôi
          </Link>
        </div>

        {/* 1. Sản phẩm muốn thử */}
        <section className="flow-card fit-card">
          <h2 className="fit-card__title">
            <span>1. Sản phẩm muốn thử ({items.length}/{maxItems})</span>
            <span className="fit-card__sub">Chọn tối đa {maxItems} sản phẩm</span>
          </h2>

          {initProductError && (
            <div className="form-alert" role="alert">
              {initProductError}
            </div>
          )}

          {items.length > 0 && (
            <div className="fit-items">
              {items.map((item) => (
                <div className="fit-item" key={item.productId}>
                  {item.thumbnailUrl ? (
                    <img className="fit-item__thumb" src={item.thumbnailUrl} alt={item.name} />
                  ) : (
                    <div className="fit-item__thumb" aria-hidden="true" />
                  )}
                  <div className="fit-item__info">
                    <Link className="fit-item__name" to={`/products/${item.slug}`}>
                      {item.name}
                    </Link>
                  </div>
                  <div className="fit-item__controls">
                    <select
                      className="fit-item__select"
                      aria-label={`Chọn size cho ${item.name}`}
                      value={item.size ?? ""}
                      onChange={(e) => updateItemSize(item.productId, e.target.value)}
                    >
                      <option value="">Chưa chắc</option>
                      {item.sizes.map((s) => (
                        <option key={s} value={s}>
                          Size {s}
                        </option>
                      ))}
                    </select>
                    <button
                      type="button"
                      className="rental-btn"
                      onClick={() => removeItem(item.productId)}
                    >
                      Bỏ
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}

          <div className="fit-search">
            <input
              type="search"
              className="fit-search__input"
              value={searchText}
              disabled={items.length >= maxItems}
              aria-label="Tìm thêm sản phẩm"
              placeholder={
                items.length >= maxItems
                  ? `Tối đa ${maxItems} sản phẩm`
                  : "Tìm thêm sản phẩm..."
              }
              onChange={(e) => setSearchText(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === "Enter") e.preventDefault();
              }}
            />
            {items.length < maxItems && (
              <p className="fit-reminder" style={{ marginTop: 6 }}>
                Gõ ít nhất 2 ký tự để tìm sản phẩm
              </p>
            )}
            {items.length >= maxItems && (
              <p className="fit-reminder" style={{ marginTop: 6 }}>
                Tối đa {maxItems} sản phẩm
              </p>
            )}
            {searching && (
              <p className="fit-reminder" style={{ marginTop: 6 }}>
                Đang tải...
              </p>
            )}
            {searchResults && !searching && (
              <div className="fit-search__results">
                {searchResults.length === 0 ? (
                  <p className="fit-reminder" style={{ padding: "10px 12px" }}>
                    Không tìm thấy sản phẩm phù hợp
                  </p>
                ) : (
                  searchResults.map((p) => {
                    const alreadyAdded = items.some((x) => x.productId === p.id);
                    return (
                      <button
                        key={p.id}
                        type="button"
                        className="fit-search__option"
                        disabled={alreadyAdded || addingSlug === p.slug}
                        onClick={() => addProductBySlug(p.slug)}
                      >
                        {p.image ? (
                          <img className="fit-search__thumb" src={p.image} alt="" />
                        ) : (
                          <span className="fit-search__thumb" aria-hidden="true" />
                        )}
                        <span style={{ flex: 1 }}>{p.name}</span>
                        <span className="fit-card__sub">
                          {alreadyAdded ? "Đã chọn" : addingSlug === p.slug ? "Đang thêm..." : "+ Thêm"}
                        </span>
                      </button>
                    );
                  })
                )}
              </div>
            )}
          </div>
          {fieldErrors.items && <span className="field-error">{fieldErrors.items}</span>}
        </section>

        {/* 2. Chọn ngày & 3. Khung giờ */}
        <section className="flow-card fit-card">
          <h2 className="fit-card__title">2. Chọn ngày &amp; khung giờ</h2>

          {slotsError ? (
            <div className="rental-state">
              <div className="form-alert" role="alert">
                {slotsError}
              </div>
              <div>
                <button
                  type="button"
                  className="rental-btn"
                  onClick={() => setSlotsReloadKey((k) => k + 1)}
                >
                  Thử lại
                </button>
              </div>
            </div>
          ) : !slotsData && slotsLoading ? (
            <p className="detail-muted">Đang tải...</p>
          ) : (
            <>
              <div className="fit-dates" role="group" aria-label="Chọn ngày thử">
                {dateList.map((day) => {
                  const active = day === selectedDate;
                  return (
                    <button
                      key={day}
                      type="button"
                      className={`fit-date-btn${active ? " is-selected" : ""}`}
                      aria-pressed={active}
                      onClick={() => handleSelectDate(day)}
                    >
                      <small>{weekdayShort(day)}</small>
                      <b>{formatDateShort(day)}</b>
                    </button>
                  );
                })}
              </div>

              {slotsLoading ? (
                <p className="detail-muted">Đang tải...</p>
              ) : (
                <div className="fit-slots" role="group" aria-label="Chọn khung giờ">
                  {(slotsData?.slots ?? []).map((slot) => {
                    const selected = selectedHour === slot.hour;
                    const disabled = !slot.available;
                    let subLabel = `Còn ${slot.free} chỗ`;
                    if (disabled) {
                      subLabel = slot.free === 0 ? "Hết chỗ" : "Đã qua";
                    } else if (slot.free === 1) {
                      subLabel = "Còn 1 chỗ";
                    }
                    return (
                      <button
                        key={slot.hour}
                        type="button"
                        disabled={disabled}
                        aria-pressed={selected}
                        className={`fit-slot-btn${selected ? " is-selected" : ""}${
                          !disabled && slot.free === 1 ? " fit-slot-btn--low" : ""
                        }`}
                        onClick={() => {
                          setSelectedHour(slot.hour);
                          setFieldErrors((prev) => ({ ...prev, slot: "" }));
                        }}
                      >
                        <strong>{slot.label}</strong>
                        <span>{subLabel}</span>
                      </button>
                    );
                  })}
                </div>
              )}
            </>
          )}
          {fieldErrors.slot && <span className="field-error">{fieldErrors.slot}</span>}
        </section>

        {/* 4. Thông tin liên hệ */}
        <section className="flow-card fit-card">
          <h2 className="fit-card__title">3. Thông tin liên hệ</h2>

          <div className="fit-fields">
            <div className="fit-field">
              <label htmlFor="fitting-name">Họ tên</label>
              <input
                id="fitting-name"
                type="text"
                autoComplete="name"
                value={customerName}
                aria-invalid={Boolean(fieldErrors.customerName)}
                onChange={(e) => {
                  const val = e.target.value;
                  setCustomerName(val);
                  if (fieldErrors.customerName) {
                    setFieldErrors((prev) => ({ ...prev, customerName: validateFullName(val) }));
                  }
                }}
              />
              {fieldErrors.customerName && <span className="field-error">{fieldErrors.customerName}</span>}
            </div>

            <div className="fit-field">
              <label htmlFor="fitting-phone">Số điện thoại</label>
              <input
                id="fitting-phone"
                type="tel"
                autoComplete="tel"
                value={customerPhone}
                aria-invalid={Boolean(fieldErrors.customerPhone)}
                onChange={(e) => {
                  const val = e.target.value;
                  setCustomerPhone(val);
                  if (fieldErrors.customerPhone) {
                    setFieldErrors((prev) => ({ ...prev, customerPhone: validatePhone(val) }));
                  }
                }}
              />
              {fieldErrors.customerPhone && <span className="field-error">{fieldErrors.customerPhone}</span>}
            </div>

            <div className="fit-field fit-field--full">
              <label htmlFor="fitting-note">
                <span>Ghi chú (không bắt buộc)</span>
                <span className="fit-field__count">{note.length}/500</span>
              </label>
              <textarea
                id="fitting-note"
                rows={3}
                maxLength={500}
                value={note}
                onChange={(e) => {
                  const val = e.target.value;
                  setNote(val);
                  if (fieldErrors.note) {
                    setFieldErrors((prev) => ({
                      ...prev,
                      note: val.trim().length > 500 ? "Ghi chú tối đa 500 ký tự" : "",
                    }));
                  }
                }}
              />
              {fieldErrors.note && <span className="field-error">{fieldErrors.note}</span>}
            </div>
          </div>

          <p className="fit-reminder">Lịch thử không giữ đồ và không thu tiền.</p>

          {submitError && (
            <div className="form-alert" role="alert">
              {submitError}
            </div>
          )}

          <div>
            <button
              type="submit"
              className="rental-btn rental-btn--primary"
              disabled={submitting}
            >
              {submitting ? "Đang đặt lịch..." : "Đặt lịch"}
            </button>
          </div>
        </section>
      </form>
    </main>
  );
}
