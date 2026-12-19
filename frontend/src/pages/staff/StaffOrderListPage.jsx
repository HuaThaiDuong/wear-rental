import { useEffect, useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import OrderStatusBadge from "../../components/OrderStatusBadge.jsx";
import Pagination from "../../components/Pagination.jsx";
import { formatVND } from "../../utils/format.js";
import { formatDateShort } from "../../utils/dates.js";
import { ORDER_CHANNEL, STAFF_TABS, isAwaitingPickupPayment } from "../../utils/orders.js";
import { toQuery } from "../../utils/query.js";
import "../../styles/staff-orders.css";

const LIMIT = 20;
const SORT_OPTIONS = [
  { value: "newest", label: "Mới nhất" },
  { value: "pickup", label: "Ngày nhận gần nhất" },
];

function parsePage(value) {
  const parsed = Number.parseInt(value, 10);
  return Number.isFinite(parsed) && parsed > 0 ? parsed : 1;
}

function formatRentalRange(startDate, endDate) {
  if (!startDate || !endDate) return "—";
  return formatDateShort(startDate) + " – " + formatDateShort(endDate);
}

export default function StaffOrderListPage() {
  const [params, setParams] = useSearchParams();
  const navigate = useNavigate();

  const rawTab = params.get("tab") ?? "all";
  const tab = STAFF_TABS.find((item) => item.key === rawTab) ?? STAFF_TABS[0];
  const tabKey = tab.key;
  const q = params.get("q") ?? "";
  const from = params.get("from") ?? "";
  const to = params.get("to") ?? "";
  const rawSort = params.get("sort") ?? "newest";
  const sort = SORT_OPTIONS.some((item) => item.value === rawSort) ? rawSort : "newest";
  const page = parsePage(params.get("page"));
  const status = tab.statuses.join(",");
  const dateRangeError =
    from && to && from > to ? "Ngày nhận từ không được sau ngày nhận đến." : "";
  const filtering = Boolean(q || from || to || tabKey !== "all" || sort !== "newest");

  const [draft, setDraft] = useState(q);
  const [data, setData] = useState(null);
  const [error, setError] = useState("");
  const [retryKey, setRetryKey] = useState(0);

  useEffect(() => setDraft(q), [q]);

  useEffect(() => {
    let ignore = false;
    setData(null);
    setError("");

    if (dateRangeError) {
      return () => {
        ignore = true;
      };
    }

    api
      .get(
        "/staff/orders" +
          toQuery({ q, status, from, to, sort, page, limit: LIMIT }),
      )
      .then((result) => {
        if (!ignore) setData(result);
      })
      .catch((err) => {
        if (!ignore) setError(err.message);
      });

    return () => {
      ignore = true;
    };
  }, [q, status, from, to, sort, page, dateRangeError, retryKey]);

  function update(patch) {
    const next = { tab: tabKey, q, from, to, sort, page: 1, ...patch };
    setParams(
      toQuery({
        tab: next.tab,
        q: next.q,
        from: next.from,
        to: next.to,
        sort: next.sort,
        page: next.page,
      }),
    );
  }

  function clearFilters() {
    setDraft("");
    setParams(toQuery({ tab: "all", sort: "newest", page: 1 }));
  }

  function openOrder(id) {
    navigate("/staff/orders/" + id);
  }

  function handleRowKeyDown(event, id) {
    if (event.key === "Enter" || event.key === " ") {
      event.preventDefault();
      openOrder(id);
    }
  }

  let body;
  if (dateRangeError) {
    body = (
      <div className="state" role="status">
        <p>Điều chỉnh khoảng ngày nhận để xem danh sách đơn.</p>
      </div>
    );
  } else if (error) {
    body = (
      <div className="state" role="alert">
        <p>{error}</p>
        <button
          type="button"
          className="btn"
          onClick={() => setRetryKey((key) => key + 1)}
        >
          Thử lại
        </button>
      </div>
    );
  } else if (!data) {
    body = <div className="state" role="status">Đang tải...</div>;
  } else if (!data.items?.length) {
    body = (
      <div className="state">
        <b>Không có đơn phù hợp</b>
        {filtering && (
          <button type="button" className="btn" onClick={clearFilters}>
            Xóa bộ lọc
          </button>
        )}
      </div>
    );
  } else {
    body = (
      <div className="so-table-wrap so-list-scroll">
        <table className="t so-list-table">
          <thead>
            <tr>
              <th>Mã đơn</th>
              <th>Khách</th>
              <th>Nhận – Trả</th>
              <th className="r">Số món</th>
              <th className="r">Tổng tiền</th>
              <th>Kênh</th>
              <th>Trạng thái</th>
            </tr>
          </thead>
          <tbody>
            {data.items.map((row) => (
              <tr
                key={row.id}
                className="so-list-row"
                role="link"
                tabIndex={0}
                aria-label={"Mở chi tiết đơn " + row.code}
                onClick={() => openOrder(row.id)}
                onKeyDown={(event) => handleRowKeyDown(event, row.id)}
              >
                <td className="num so-list-code">{row.code}</td>
                <td>
                  <strong>{row.customerName || "Khách tại quầy"}</strong>
                  <span className="sub">{row.customerPhone || "—"}</span>
                </td>
                <td className="num so-list-dates">
                  {formatRentalRange(row.startDate, row.endDate)}
                </td>
                <td className="r num">{row.itemCount ?? 0}</td>
                <td className="r num so-list-total">{formatVND(row.totalAmount)}</td>
                <td>{ORDER_CHANNEL[row.channel]?.label ?? row.channel ?? "—"}</td>
                <td><OrderStatusBadge status={row.status} awaitingPickup={isAwaitingPickupPayment(row)} /></td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    );
  }

  return (
    <div className="so-page so-list-page">
      <div className="so-head so-list-head">
        <div>
          <div className="so-head__title"><h1>Đơn thuê</h1></div>
          <p className="so-head__sub">Theo dõi và tìm đơn thuê của khách.</p>
        </div>
      </div>

      <div className="so-list-tabs" role="tablist" aria-label="Lọc theo trạng thái đơn">
        {STAFF_TABS.map((item) => (
          <button
            key={item.key}
            type="button"
            role="tab"
            aria-selected={tabKey === item.key}
            className="so-list-tab"
            onClick={() => update({ tab: item.key })}
          >
            {item.label}
          </button>
        ))}
      </div>

      <div className="so-list-toolbar">
        <form
          className="so-list-search"
          role="search"
          onSubmit={(event) => {
            event.preventDefault();
            update({ q: draft.trim() });
          }}
        >
          <label className="so-list-visually-hidden" htmlFor="staff-order-search">
            Tìm đơn thuê
          </label>
          <input
            id="staff-order-search"
            className="inp"
            type="search"
            placeholder="Mã đơn, tên khách hoặc số điện thoại"
            value={draft}
            onChange={(event) => setDraft(event.target.value)}
          />
          <button type="submit" className="btn">Tìm</button>
        </form>

        <div className="so-list-date-fields">
          <div className="so-list-date-field">
            <label htmlFor="staff-order-from">Ngày nhận từ</label>
            <input
              id="staff-order-from"
              className="inp"
              type="date"
              value={from}
              aria-invalid={Boolean(dateRangeError)}
              aria-describedby={dateRangeError ? "staff-order-date-error" : undefined}
              onChange={(event) => update({ from: event.target.value })}
            />
          </div>
          <div className="so-list-date-field">
            <label htmlFor="staff-order-to">Đến</label>
            <input
              id="staff-order-to"
              className="inp"
              type="date"
              value={to}
              aria-invalid={Boolean(dateRangeError)}
              aria-describedby={dateRangeError ? "staff-order-date-error" : undefined}
              onChange={(event) => update({ to: event.target.value })}
            />
          </div>
          {dateRangeError && (
            <span id="staff-order-date-error" className="so-list-date-error" role="alert">
              {dateRangeError}
            </span>
          )}
        </div>

        <label className="so-list-sort-field">
          <span>Sắp xếp</span>
          <select
            className="inp"
            value={sort}
            onChange={(event) => update({ sort: event.target.value })}
          >
            {SORT_OPTIONS.map((option) => (
              <option key={option.value} value={option.value}>{option.label}</option>
            ))}
          </select>
        </label>

        {filtering && (
          <button type="button" className="btn so-list-clear" onClick={clearFilters}>
            Xóa bộ lọc
          </button>
        )}
      </div>

      <section className="card so-list-card" aria-label="Danh sách đơn thuê">
        {body}
      </section>

      {data && !error && !dateRangeError && (
        <>
          <p className="so-list-count">{data.totalItems ?? 0} đơn</p>
          <Pagination
            page={page}
            totalPages={data.totalPages}
            onChange={(nextPage) => update({ page: nextPage })}
          />
        </>
      )}
    </div>
  );
}
