import { useEffect, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import Icon from "../../components/Icon.jsx";
import Pagination from "../../components/Pagination.jsx";
import { ITEM_STATUS, SIZES } from "../../utils/catalog.js";
import { formatDateShort } from "../../utils/dates.js";
import { formatVND } from "../../utils/format.js";
import { toQuery } from "../../utils/query.js";
import "../../styles/forms.css";
import "../../styles/staff-inventory.css";

const LIMIT = 20;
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

export default function StaffInventoryPage() {
  const [params, setParams] = useSearchParams();
  const q = params.get("q") ?? "";
  const status = validEnum(params.get("status") ?? "", ITEM_STATUSES);
  const size = validEnum(params.get("size") ?? "", SIZES.map((item) => item.value));
  const page = Math.max(1, Number.parseInt(params.get("page") ?? "", 10) || 1);
  const filtering = Boolean(q || status || size);

  const [draft, setDraft] = useState(q);
  const [data, setData] = useState(null);
  const [error, setError] = useState("");
  const [rowErrors, setRowErrors] = useState({});
  const [pendingIds, setPendingIds] = useState({});
  const [reloadKey, setReloadKey] = useState(0);

  // Keep the text box in sync with URL changes, including browser Back/Forward.
  useEffect(() => setDraft(q), [q]);

  useEffect(() => {
    let ignore = false;
    setData(null);
    setError("");
    api
      .get("/staff/items" + toQuery({ q, status, size, page, limit: LIMIT }))
      .then((response) => {
        if (!ignore) setData(response);
      })
      .catch((requestError) => {
        if (!ignore) setError(requestError.message || "Không tải được kho đồ");
      });
    return () => {
      ignore = true;
    };
  }, [q, status, size, page, reloadKey]);

  function update(patch) {
    const next = { q, status, size, page: 1, ...patch };
    setParams(toQuery({ ...next, page: next.page > 1 ? next.page : null }));
  }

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
  if (error) {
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
              <tr key={row.id}>
                <td className="num staff-inventory__code">{row.code}</td>
                <td>
                  <div className="staff-inventory__product">
                    {row.thumbnailUrl
                      ? <img src={row.thumbnailUrl} alt="" loading="lazy" />
                      : <span className="staff-inventory__thumb-empty"><Icon name="i-hanger" size={21} /></span>}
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

      <section className="card staff-inventory__card" aria-label="Danh sách bộ đồ">
        {body}
      </section>

      {data && !error && (
        <div className="staff-inventory__footer">
          <span>{data.totalItems} bộ đồ</span>
          <Pagination page={page} totalPages={data.totalPages} onChange={(nextPage) => update({ page: nextPage })} />
        </div>
      )}
    </div>
  );
}
