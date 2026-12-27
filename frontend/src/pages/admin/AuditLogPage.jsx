import { useEffect, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import Pagination from "../../components/Pagination.jsx";
import { AUDIT_ACTION, AUDIT_GROUPS, AUDIT_TARGET } from "../../utils/audit.js";
import { readDate } from "../../utils/dates.js";
import { formatDateTime } from "../../utils/format.js";
import { toQuery } from "../../utils/query.js";
import "../../styles/audit-log.css";

const LIMIT = 30;

function parsePage(value) {
  const n = Number.parseInt(value, 10);
  return Number.isFinite(n) && n > 0 ? n : 1;
}

export default function AuditLogPage() {
  const [params, setParams] = useSearchParams();

  const rawGroup = params.get("group") ?? "";
  const group = Object.hasOwn(AUDIT_GROUPS, rawGroup) ? rawGroup : "";
  const from = readDate(params.get("from")) ?? "";
  const to = readDate(params.get("to")) ?? "";
  const q = params.get("q") ?? "";
  const page = parsePage(params.get("page"));

  const [draft, setDraft] = useState(q);
  const [data, setData] = useState(null);
  const [error, setError] = useState("");
  const [retryKey, setRetryKey] = useState(0);

  useEffect(() => setDraft(q), [q]);

  useEffect(() => {
    let ignore = false;
    setData(null);
    setError("");
    api
      .get(
        "/admin/audit-logs" +
          toQuery({ action: AUDIT_GROUPS[group]?.actions, q, from, to, page, limit: LIMIT }),
      )
      .then((res) => {
        if (!ignore) setData(res);
      })
      .catch((err) => {
        if (!ignore) setError(err.message || "Không tải được nhật ký thao tác");
      });
    return () => {
      ignore = true;
    };
  }, [group, from, to, q, page, retryKey]);

  // Đổi bộ lọc thì về trang 1
  function update(patch) {
    const next = { group, from, to, q, page: 1, ...patch };
    setParams(toQuery({ ...next, page: next.page > 1 ? next.page : null }));
  }

  function handleSearch(event) {
    event.preventDefault();
    update({ q: draft.trim() });
  }

  let body;
  if (error) {
    body = (
      <div className="state" role="alert">
        <p>{error}</p>
        <button type="button" className="btn" onClick={() => setRetryKey((k) => k + 1)}>
          Thử lại
        </button>
      </div>
    );
  } else if (!data) {
    body = <div className="state" role="status">Đang tải...</div>;
  } else if (!data.items.length) {
    body = <div className="state">Không có thao tác nào</div>;
  } else {
    body = (
      <div className="aud-scroll">
        <table className="t aud-table">
          <thead>
            <tr>
              <th>Thời điểm</th>
              <th>Người làm</th>
              <th>Thao tác</th>
              <th>Đối tượng</th>
              <th>Chi tiết</th>
              <th>IP</th>
            </tr>
          </thead>
          <tbody>
            {data.items.map((row) => (
              <tr key={row.id}>
                <td className="aud-nowrap">{formatDateTime(row.createdAt)}</td>
                <td className="aud-text">
                  {row.actorName ?? row.actorEmail ?? "—"}
                  {row.actorName && <span className="aud-sub">{row.actorEmail}</span>}
                </td>
                <td className="aud-action">
                  <b>{AUDIT_ACTION[row.action] ?? row.action}</b>
                </td>
                <td className="aud-text">
                  {row.targetLabel ?? "—"}
                  <span className="aud-sub">{AUDIT_TARGET[row.targetType] ?? row.targetType}</span>
                </td>
                <td className="aud-detail">{row.detail ?? "—"}</td>
                <td className="aud-ip">{row.ip ?? "—"}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    );
  }

  return (
    <div className="aud-page">
      <h1>Nhật ký thao tác</h1>

      <div className="card aud-card">
        <div className="card__body">
          <div className="aud-toolbar">
            <form className="aud-search" role="search" onSubmit={handleSearch}>
              <input
                className="inp"
                type="search"
                maxLength={100}
                aria-label="Tìm email người làm hoặc đối tượng"
                placeholder="Email người làm, tên đối tượng..."
                value={draft}
                onChange={(e) => setDraft(e.target.value)}
              />
              <button type="submit" className="btn">
                Tìm
              </button>
            </form>
            <label className="aud-field">
              Nhóm thao tác
              <select className="inp" value={group} onChange={(e) => update({ group: e.target.value })}>
                <option value="">Tất cả</option>
                {Object.entries(AUDIT_GROUPS).map(([key, g]) => (
                  <option key={key} value={key}>
                    {g.label}
                  </option>
                ))}
              </select>
            </label>
            <label className="aud-field">
              Từ ngày
              <input
                className="inp"
                type="date"
                value={from}
                max={to || undefined}
                onChange={(e) => update({ from: e.target.value })}
              />
            </label>
            <label className="aud-field">
              Đến ngày
              <input
                className="inp"
                type="date"
                value={to}
                min={from || undefined}
                onChange={(e) => update({ to: e.target.value })}
              />
            </label>
          </div>

          {body}
        </div>
      </div>

      {data && (
        <Pagination page={page} totalPages={data.totalPages} onChange={(next) => update({ page: next })} />
      )}
    </div>
  );
}
