import { useEffect, useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import Pagination from "../../components/Pagination.jsx";
import RiskBadge from "../../components/RiskBadge.jsx";
import { formatDateShort } from "../../utils/dates.js";
import { formatVND } from "../../utils/format.js";
import { CUSTOMER_RISK } from "../../utils/orders.js";
import { toQuery } from "../../utils/query.js";
import "../../styles/customers.css";

const LIMIT = 20;
const SORT_OPTIONS = [
  { value: "recent", label: "Đơn gần nhất" },
  { value: "orders", label: "Nhiều đơn" },
  { value: "spent", label: "Chi nhiều" },
  { value: "newest", label: "Mới đăng ký" },
];

function parsePage(value) {
  const n = Number.parseInt(value, 10);
  return Number.isFinite(n) && n > 0 ? n : 1;
}

export default function CustomerListPage() {
  const [params, setParams] = useSearchParams();
  const navigate = useNavigate();

  const q = params.get("q") ?? "";
  const rawRisk = params.get("risk") ?? "";
  const risk = CUSTOMER_RISK[rawRisk] ? rawRisk : "";
  const rawSort = params.get("sort") ?? "recent";
  const sort = SORT_OPTIONS.some((s) => s.value === rawSort) ? rawSort : "recent";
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
      .get("/staff/customers" + toQuery({ q, risk, sort, page, limit: LIMIT }))
      .then((res) => {
        if (!ignore) setData(res);
      })
      .catch((err) => {
        if (!ignore) setError(err.message || "Không tải được danh sách khách hàng");
      });
    return () => {
      ignore = true;
    };
  }, [q, risk, sort, page, retryKey]);

  function update(patch) {
    const next = { q, risk, sort, page: 1, ...patch };
    setParams(
      toQuery({
        q: next.q,
        risk: next.risk,
        sort: next.sort === "recent" ? null : next.sort,
        page: next.page > 1 ? next.page : null,
      }),
    );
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
  } else if (!data.items?.length) {
    body = <div className="state">Không tìm thấy khách hàng nào</div>;
  } else {
    body = (
      <div className="cust-scroll">
        <table className="t cust-table">
          <thead>
            <tr>
              <th>Khách hàng</th>
              <th>SĐT</th>
              <th className="r">Số đơn</th>
              <th className="r">Đang thuê</th>
              <th className="r">Tổng chi</th>
              <th>Đơn gần nhất</th>
              <th>Rủi ro</th>
            </tr>
          </thead>
          <tbody>
            {data.items.map((row) => (
              <tr
                key={row.id}
                tabIndex={0}
                className="cust-row"
                onClick={() => navigate(`/staff/customers/${row.id}`)}
                onKeyDown={(e) => {
                  if (e.key === "Enter" || e.key === " ") {
                    e.preventDefault();
                    navigate(`/staff/customers/${row.id}`);
                  }
                }}
              >
                <td>
                  <b>{row.fullName}</b>
                  <span className="cust-sub">{row.email}</span>
                </td>
                <td>{row.phone || "—"}</td>
                <td className="r num">{row.orderCount}</td>
                <td className="r num">{row.activeCount}</td>
                <td className="r num">{formatVND(row.totalSpent)}</td>
                <td>{row.lastOrderAt ? formatDateShort(row.lastOrderAt.slice(0, 10)) : "—"}</td>
                <td>
                  <RiskBadge risk={row.risk} flags={row.flags} />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    );
  }

  return (
    <div className="cust-page">
      <div className="cust-head">
        <h1>Khách hàng</h1>
      </div>

      <div className="card cust-card">
        <div className="card__body" style={{ display: "grid", gap: 14 }}>
          <div className="cust-toolbar">
            <form className="cust-search" role="search" onSubmit={handleSearch}>
              <input
                className="inp"
                type="search"
                aria-label="Tìm khách hàng"
                placeholder="Tìm tên, email, SĐT..."
                value={draft}
                onChange={(e) => setDraft(e.target.value)}
              />
              <button type="submit" className="btn">
                Tìm
              </button>
            </form>

            <label className="cust-select-field">
              Rủi ro
              <select
                className="inp"
                value={risk}
                onChange={(e) => update({ risk: e.target.value })}
              >
                <option value="">Tất cả</option>
                <option value="HIGH">Rủi ro cao</option>
                <option value="MEDIUM">Cần lưu ý</option>
                <option value="LOW">Bình thường</option>
              </select>
            </label>

            <label className="cust-select-field">
              Sắp xếp
              <select
                className="inp"
                value={sort}
                onChange={(e) => update({ sort: e.target.value })}
              >
                {SORT_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </label>
          </div>

          {body}
        </div>
      </div>

      {data && (
        <Pagination
          page={page}
          totalPages={data.totalPages}
          onChange={(nextPage) =>
            setParams(
              toQuery({
                q,
                risk,
                sort: sort === "recent" ? null : sort,
                page: nextPage > 1 ? nextPage : null,
              }),
            )
          }
        />
      )}
    </div>
  );
}
