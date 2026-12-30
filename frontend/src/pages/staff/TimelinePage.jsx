import { useEffect, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import Pagination from "../../components/Pagination.jsx";
import TimelineGrid, { LEGEND } from "../../components/staff/TimelineGrid.jsx";
import { ITEM_STATUS, SIZES } from "../../utils/catalog.js";
import { addDays, formatDate, readDate } from "../../utils/dates.js";
import { toQuery } from "../../utils/query.js";
import "../../styles/staff-orders.css";
import "../../styles/timeline.css";

const LIMIT = 30;
const DAY_OPTIONS = [7, 14, 31];
const DEFAULT_DAYS = 14;
const STATUSES = Object.keys(ITEM_STATUS).filter((status) => status !== "RETIRED");

export default function TimelinePage() {
  const [params, setParams] = useSearchParams();
  const from = readDate(params.get("from")) ?? ""; // "": backend lấy hôm nay
  const days = DAY_OPTIONS.find((n) => String(n) === params.get("days")) ?? DEFAULT_DAYS;
  const q = params.get("q") ?? "";
  const size = SIZES.some((s) => s.value === params.get("size")) ? params.get("size") : "";
  const page = Math.max(1, Number.parseInt(params.get("page") ?? "", 10) || 1);
  const filtering = Boolean(q || size);

  const [draft, setDraft] = useState(q);
  const query = toQuery({ from, days, q, size, status: STATUSES, page, limit: LIMIT });
  // Đang tải khoảng mới thì vẫn giữ lưới cũ (làm mờ) để không mất chỗ đang cuộn. rows: đổi thì là danh sách bộ khác
  const [loaded, setLoaded] = useState(null); // { ...TimelineDto, query, rows }
  const loading = loaded?.query !== query;
  const [error, setError] = useState("");
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => setDraft(q), [q]);

  function update(patch, options) {
    const next = { from, days, q, size, page: 1, ...patch };
    setParams(toQuery({ ...next, page: next.page > 1 ? next.page : null }), options);
  }

  useEffect(() => {
    let ignore = false;
    setError("");
    api
      .get("/staff/timeline" + query)
      .then((res) => {
        if (ignore) return;
        // page trên URL quá lớn (hoặc bộ ở trang cuối vừa ngừng dùng): lùi về trang còn bộ đồ
        if (!res.items.length && page > 1) {
          update({ page: Math.max(1, Math.min(page - 1, res.totalPages)) }, { replace: true });
        } else {
          setLoaded({ ...res, query, rows: toQuery({ q, size, page }) });
        }
      })
      .catch((err) => {
        if (!ignore) setError(err.message);
      });
    return () => {
      ignore = true;
    };
  }, [query, reloadKey]);

  // Hôm nay theo máy chủ; chưa có response nào thì chưa lùi/tiến được
  const start = from || loaded?.today;
  const move = (n) => update({ from: addDays(start, n), page });

  const clearFilters = filtering && (
    <button type="button" className="btn" onClick={() => { setDraft(""); update({ q: "", size: "" }); }}>Xóa bộ lọc</button>
  );

  let body;
  if (error) {
    body = (
      <div className="state" role="alert">
        <p>{error}</p>
        <button type="button" className="btn" onClick={() => setReloadKey((key) => key + 1)}>Thử lại</button>
      </div>
    );
  } else if (!loaded) {
    body = <div className="state" role="status">Đang tải...</div>;
  } else if (!loaded.items.length) {
    body = (
      <div className="state">
        <b>{loading ? "Đang tải..." : "Không có bộ đồ phù hợp"}</b>
        {clearFilters}
      </div>
    );
  } else {
    body = <TimelineGrid key={loaded.rows} data={loaded} />;
  }

  return (
    <div className="so-page">
      <div className="so-head">
        <div>
          <div className="so-head__title"><h1>Lịch tồn kho</h1></div>
          <p className="so-head__sub">Lịch của từng bộ đồ theo ngày. Bấm vào thanh để mở đơn hoặc phiếu.</p>
        </div>
      </div>

      <div className="tl-controls">
        <div className="tl-group">
          <button type="button" className="btn" aria-label={`Lùi ${days} ngày`} disabled={!start} onClick={() => move(-days)}>‹</button>
          <button type="button" className="btn" onClick={() => update({ from: "", page })}>Hôm nay</button>
          <button type="button" className="btn" aria-label={`Tiến ${days} ngày`} disabled={!start} onClick={() => move(days)}>›</button>
        </div>
        <div className="tl-group" role="group" aria-label="Số ngày xem">
          {DAY_OPTIONS.map((n) => (
            <button
              key={n}
              type="button"
              className={n === days ? "btn pri" : "btn"}
              aria-pressed={n === days}
              onClick={() => update({ days: n, page })}
            >
              {n} ngày
            </button>
          ))}
        </div>
        {loaded && !error && (
          <b className="tl-range num" role="status">
            {loading ? "Đang tải..." : `${formatDate(loaded.from)} – ${formatDate(loaded.to)}`}
          </b>
        )}
      </div>

      <div className="so-list-toolbar tl-toolbar">
        <form
          className="so-list-search"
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
        <select className="inp" aria-label="Size" value={size} onChange={(event) => update({ size: event.target.value })}>
          <option value="">Tất cả size</option>
          {SIZES.map((s) => (
            <option key={s.value} value={s.value}>{s.label}</option>
          ))}
        </select>
      </div>

      <ul className="tl-legend" aria-label="Chú thích màu">
        {LEGEND.map(([className, label]) => (
          <li key={label}><i className={`tl-bar ${className}`} aria-hidden="true" />{label}</li>
        ))}
      </ul>

      <section className={loading && loaded ? "card tl-card tl-card--loading" : "card tl-card"} aria-label="Lịch theo bộ đồ" aria-busy={loading}>
        {body}
      </section>

      {loaded && !error && (
        <>
          <p className="so-list-count">{loaded.totalItems} bộ, không tính bộ đã ngừng dùng</p>
          <Pagination page={page} totalPages={loaded.totalPages} onChange={(nextPage) => update({ page: nextPage })} />
        </>
      )}
    </div>
  );
}
