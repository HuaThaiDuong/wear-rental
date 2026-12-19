import { useEffect, useRef, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import Icon from "../../components/Icon.jsx";
import Pagination from "../../components/Pagination.jsx";
import { ITEM_STATUS, SIZES } from "../../utils/catalog.js";
import { formatDateShort } from "../../utils/dates.js";
import { toQuery } from "../../utils/query.js";
import "../../styles/forms.css";
import "../../styles/staff-inventory.css";

const LIMIT = 20;
const ITEMS_LIMIT = 100;
const ITEM_STATUSES = Object.keys(ITEM_STATUS);
const EDITABLE_STATUSES = ITEM_STATUSES.filter((status) => status !== "RENTED");
const STATUS_PILL = {
  AVAILABLE: "p-ok",
  RENTED: "p-conf",
  CLEANING: "p-new",
  REPAIR: "p-bad",
  RETIRED: "p-mute",
};

function validEnum(value, allowed) {
  return allowed.includes(value) ? value : "";
}

// Tải lại cùng bộ lọc: sản phẩm vừa hết bộ khớp (vd lọc Đang giặt rồi đổi sang Sẵn sàng) không còn trong kết quả mới,
// vẫn giữ dòng đó lại để không đóng phần nhân viên đang mở. Đổi bộ lọc hoặc trang thì mới bỏ.
function mergeRows(current, query, rows) {
  if (current?.query !== query) return rows;
  const fresh = new Map(rows.map((row) => [row.productId, row]));
  const kept = current.items.map((row) => fresh.get(row.productId) ?? { ...row, matchedItems: 0 });
  const keptIds = new Set(kept.map((row) => row.productId));
  return [...kept, ...rows.filter((row) => !keptIds.has(row.productId))];
}

function Thumb({ url }) {
  return url
    ? <img src={url} alt="" loading="lazy" />
    : <span className="staff-inventory__thumb-empty"><Icon name="i-hanger" size={21} /></span>;
}

// Phần mở ra dưới một dòng sản phẩm: các bộ của sản phẩm đó, theo bộ lọc trạng thái và size của trang.
// searchCode: từ khóa viết hoa; bộ có mã tem đúng bằng nó được tô nổi và cuộn tới khi bảng tải xong.
// onChanged(trạng thái cũ, trạng thái mới) gọi sau khi đổi xong một bộ.
function ProductItems({ productId, status, size, searchCode, onChanged }) {
  const [data, setData] = useState(null);
  const [error, setError] = useState("");
  const [rowErrors, setRowErrors] = useState({});
  const [pendingIds, setPendingIds] = useState({});
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let ignore = false;
    setError("");
    api
      .get("/staff/items" + toQuery({ productId, status, size, limit: ITEMS_LIMIT }))
      .then((response) => {
        if (!ignore) setData(response);
      })
      .catch((requestError) => {
        if (!ignore) setError(requestError.message || "Không tải được các bộ đồ");
      });
    return () => {
      ignore = true;
    };
  }, [productId, status, size, reloadKey]);

  // Chỉ cuộn một lần lúc tải xong, không cuộn lại mỗi khi đổi trạng thái một bộ
  const matchRef = useRef(null);
  const ready = data !== null;
  useEffect(() => {
    if (ready) matchRef.current?.scrollIntoView({ block: "center" });
  }, [ready]);

  async function changeItemStatus(row, nextStatus) {
    if (pendingIds[row.id] || nextStatus === row.status) return;
    const previousStatus = row.status;
    setRowErrors((current) => ({ ...current, [row.id]: "" }));
    setPendingIds((current) => ({ ...current, [row.id]: true }));
    setData((current) => current && ({
      ...current,
      items: current.items.map((item) =>
        item.id === row.id ? { ...item, status: nextStatus } : item,
      ),
    }));

    try {
      const updatedItem = await api.patch(
        `/staff/products/${row.productId}/items/${row.id}`,
        { status: nextStatus },
      );
      setData((current) => current && ({
        ...current,
        items: current.items.map((item) =>
          item.id === row.id ? { ...item, status: updatedItem.status } : item,
        ),
      }));
      onChanged(previousStatus, updatedItem.status);
    } catch (requestError) {
      setData((current) => current && ({
        ...current,
        items: current.items.map((item) =>
          item.id === row.id ? { ...item, status: previousStatus } : item,
        ),
      }));
      setRowErrors((current) => ({
        ...current,
        [row.id]: requestError.message || "Không thể đổi trạng thái bộ đồ",
      }));
    } finally {
      setPendingIds((current) => {
        const next = { ...current };
        delete next[row.id];
        return next;
      });
    }
  }

  if (error) {
    return (
      <div className="state">
        <b>{error}</b>
        <button type="button" className="btn" onClick={() => setReloadKey((key) => key + 1)}>
          Thử lại
        </button>
      </div>
    );
  }
  if (!data) return <div className="state">Đang tải...</div>;
  if (data.items.length === 0) return <div className="state">Không có bộ đồ phù hợp</div>;
  const matchId = data.items.find((item) => item.code.toUpperCase() === searchCode)?.id;

  return (
    <>
      <div className="staff-inventory__scroll">
        <table className="t">
          <thead>
            <tr>
              <th>Mã tem</th>
              <th>Sản phẩm</th>
              <th>Size</th>
              <th>Màu</th>
              <th>Trạng thái</th>
              <th>Lịch giữ</th>
            </tr>
          </thead>
          <tbody>
            {data.items.map((row) => (
              <tr
                key={row.id}
                ref={row.id === matchId ? matchRef : undefined}
                aria-current={row.id === matchId || undefined}
              >
                <td className="num staff-inventory__code">{row.code}</td>
                <td>
                  <div className="staff-inventory__product">
                    <Thumb url={row.thumbnailUrl} />
                    <div>
                      <Link to={`/staff/products/${row.productId}/edit`}>{row.productName}</Link>
                      {row.productStatus === "HIDDEN" && <span className="sub">Đang ẩn</span>}
                    </div>
                  </div>
                </td>
                <td>{SIZES.find((item) => item.value === row.size)?.label ?? row.size}</td>
                <td>{row.color || "—"}</td>
                <td>
                  {row.status === "RENTED" ? (
                    <span className={`pill ${STATUS_PILL.RENTED}`}>{ITEM_STATUS.RENTED}</span>
                  ) : (
                    <>
                      <select
                        className="inp staff-inventory__status"
                        aria-label={`Trạng thái bộ ${row.code}`}
                        value={row.status}
                        disabled={Boolean(pendingIds[row.id])}
                        aria-invalid={Boolean(rowErrors[row.id])}
                        aria-describedby={rowErrors[row.id] ? `inventory-row-error-${row.id}` : undefined}
                        onChange={(event) => changeItemStatus(row, event.target.value)}
                      >
                        {EDITABLE_STATUSES.map((value) => (
                          <option key={value} value={value}>{ITEM_STATUS[value]}</option>
                        ))}
                      </select>
                      {rowErrors[row.id] && (
                        <span id={`inventory-row-error-${row.id}`} className="field-error staff-inventory__row-error" role="alert">
                          {rowErrors[row.id]}
                        </span>
                      )}
                    </>
                  )}
                </td>
                <td>
                  {row.booking ? (
                    <div className="staff-inventory__booking">
                      <Link to={`/staff/orders/${row.booking.orderId}`}>{row.booking.orderCode}</Link>
                      <span>{formatDateShort(row.booking.startDate)} – {formatDateShort(row.booking.endDate)}</span>
                      {row.upcomingCount > 1 && (
                        <small>và {row.upcomingCount - 1} lịch khác</small>
                      )}
                    </div>
                  ) : "—"}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {data.totalItems > data.items.length && (
        <p className="staff-inventory__more">
          Mới hiện {data.items.length}/{data.totalItems} bộ, lọc theo trạng thái hoặc size để xem các bộ còn lại
        </p>
      )}
    </>
  );
}

export default function StaffInventoryPage() {
  const [params, setParams] = useSearchParams();
  const q = params.get("q") ?? "";
  const status = validEnum(params.get("status") ?? "", ITEM_STATUSES);
  const size = validEnum(params.get("size") ?? "", SIZES.map((item) => item.value));
  const page = Math.max(1, Number.parseInt(params.get("page") ?? "", 10) || 1);
  const filtering = Boolean(q || status || size);

  const [draft, setDraft] = useState(q);
  // loaded.query: bộ lọc + trang của kết quả đang giữ. Khác query hiện tại thì coi như chưa tải;
  // trùng (tải lại sau khi đổi trạng thái) thì vẫn hiện để các dòng đang mở không bị đóng.
  const query = toQuery({ q, status, size, page, limit: LIMIT });
  const [loaded, setLoaded] = useState(null);
  const data = loaded?.query === query ? loaded : null;
  const [error, setError] = useState("");
  const [openIds, setOpenIds] = useState(() => new Set());
  const [reloadKey, setReloadKey] = useState(0);

  // Keep the text box in sync with URL changes, including browser Back/Forward.
  useEffect(() => setDraft(q), [q]);

  useEffect(() => {
    let ignore = false;
    setError("");
    api
      .get("/staff/items/products" + query)
      .then((response) => {
        if (!ignore) setLoaded((current) => ({ ...response, query, items: mergeRows(current, query, response.items) }));
      })
      .catch((requestError) => {
        if (!ignore) setError(requestError.message || "Không tải được kho đồ");
      });
    return () => {
      ignore = true;
    };
  }, [query, reloadKey]);

  // q đúng bằng một mã tem (vd link từ chi tiết đơn): mở sẵn sản phẩm chứa bộ đó
  const searchCode = q.trim().toUpperCase();
  useEffect(() => {
    if (!searchCode) return undefined;
    let ignore = false;
    api
      .get("/staff/items" + toQuery({ q, status, size, limit: ITEMS_LIMIT }))
      .then((response) => {
        const match = response.items.find((item) => item.code.toUpperCase() === searchCode);
        if (match && !ignore) setOpenIds((current) => new Set(current).add(match.productId));
      })
      .catch(() => {}); // Không mở sẵn được thì vẫn bấm tay được, lỗi tải đã hiện ở danh sách
    return () => {
      ignore = true;
    };
  }, [q, status, size]);

  function update(patch) {
    const next = { q, status, size, page: 1, ...patch };
    setParams(toQuery({ ...next, page: next.page > 1 ? next.page : null }));
  }

  function toggle(productId) {
    setOpenIds((current) => {
      const next = new Set(current);
      if (!next.delete(productId)) next.add(productId);
      return next;
    });
  }

  // Sửa số đếm ngay, rồi tải lại trang danh sách hiện tại để lấy số đúng từ máy chủ
  function handleItemChanged(productId, from, to) {
    setLoaded((current) => current && ({
      ...current,
      items: current.items.map((row) =>
        row.productId === productId
          ? {
              ...row,
              statusCounts: {
                ...row.statusCounts,
                [from]: row.statusCounts[from] - 1,
                [to]: row.statusCounts[to] + 1,
              },
            }
          : row,
      ),
    }));
    setReloadKey((key) => key + 1);
  }

  const clearFilters = filtering && (
    <button
      type="button"
      className="btn"
      onClick={() => {
        setDraft("");
        update({ q: "", status: "", size: "" });
      }}
    >
      Xóa bộ lọc
    </button>
  );

  let body;
  if (error && !data) {
    body = (
      <div className="state">
        <b>{error}</b>
        <button type="button" className="btn" onClick={() => setReloadKey((key) => key + 1)}>
          Thử lại
        </button>
        {clearFilters}
      </div>
    );
  } else if (!data) {
    body = <div className="state">Đang tải...</div>;
  } else if (data.items.length === 0) {
    body = (
      <div className="state">
        <b>Không có bộ đồ phù hợp</b>
        {clearFilters}
      </div>
    );
  } else {
    body = (
      <ul className="staff-inventory__products">
        {data.items.map((row) => {
          const open = openIds.has(row.productId);
          const panelId = `inventory-items-${row.productId}`;
          return (
            <li key={row.productId}>
              <div className="staff-inventory__row" onClick={() => toggle(row.productId)}>
                <button
                  type="button"
                  className="staff-inventory__toggle"
                  aria-expanded={open}
                  aria-controls={open ? panelId : undefined}
                  aria-label={`Các bộ của ${row.productName}`}
                >
                  {open ? "▾" : "▸"}
                </button>
                <Thumb url={row.thumbnailUrl} />
                <div className="staff-inventory__name">
                  <Link to={`/staff/products/${row.productId}/edit`} onClick={(event) => event.stopPropagation()}>
                    {row.productName}
                  </Link>
                  {row.productStatus === "HIDDEN" && <small>Đang ẩn</small>}
                </div>
                <div className="staff-inventory__meta">
                  <span>
                    <b>{row.totalItems} bộ</b>
                    {filtering && ` · khớp ${row.matchedItems}`}
                  </span>
                  <span className="staff-inventory__chips">
                    {ITEM_STATUSES.filter((value) => row.statusCounts[value] > 0).map((value) => (
                      <span key={value} className={`pill ${STATUS_PILL[value]}`}>
                        {ITEM_STATUS[value]} {row.statusCounts[value]}
                      </span>
                    ))}
                  </span>
                  <span>Có lịch giữ: {row.bookedItems}</span>
                </div>
              </div>
              {open && (
                <div id={panelId} className="staff-inventory__items">
                  <ProductItems
                    productId={row.productId}
                    status={status}
                    size={size}
                    searchCode={searchCode}
                    onChanged={(from, to) => handleItemChanged(row.productId, from, to)}
                  />
                </div>
              )}
            </li>
          );
        })}
      </ul>
    );
  }

  return (
    <div className="staff-inventory">
      <div className="ph">
        <h1>Kho đồ</h1>
      </div>

      <div className="staff-inventory__toolbar">
        <form
          className="staff-inventory__search"
          role="search"
          onSubmit={(event) => {
            event.preventDefault();
            update({ q: draft.trim() });
          }}
        >
          <input
            className="inp"
            type="search"
            aria-label="Tìm bộ đồ"
            placeholder="Mã tem hoặc tên sản phẩm"
            maxLength={100}
            value={draft}
            onChange={(event) => setDraft(event.target.value)}
          />
          <button type="submit" className="btn">Tìm</button>
        </form>
        <select
          className="inp"
          aria-label="Trạng thái bộ đồ"
          value={status}
          onChange={(event) => update({ status: event.target.value })}
        >
          <option value="">Tất cả trạng thái</option>
          {Object.entries(ITEM_STATUS).map(([value, label]) => (
            <option key={value} value={value}>{label}</option>
          ))}
        </select>
        <select
          className="inp"
          aria-label="Size"
          value={size}
          onChange={(event) => update({ size: event.target.value })}
        >
          <option value="">Tất cả size</option>
          {SIZES.map((item) => (
            <option key={item.value} value={item.value}>{item.label}</option>
          ))}
        </select>
      </div>

      <section className="card staff-inventory__card" aria-label="Kho đồ theo sản phẩm">
        {body}
      </section>

      {data && (
        <div className="staff-inventory__footer">
          <span>{data.totalItems} sản phẩm</span>
          <Pagination page={page} totalPages={data.totalPages} onChange={(nextPage) => update({ page: nextPage })} />
        </div>
      )}
    </div>
  );
}
