import { useEffect, useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import CreateAccountModal from "../../components/admin/CreateAccountModal.jsx";
import Pagination from "../../components/Pagination.jsx";
import { formatDateTime } from "../../utils/format.js";
import { ACCOUNT_STATUS, ROLE_LABEL } from "../../utils/orders.js";
import { toQuery } from "../../utils/query.js";
import "../../styles/admin-accounts.css";
import "../../styles/rental.css";

const LIMIT = 20;
const ROLES = ["CUSTOMER", "STAFF", "ADMIN"];

function parsePage(value) {
  const n = Number.parseInt(value, 10);
  return Number.isFinite(n) && n > 0 ? n : 1;
}

export default function AccountListPage() {
  const [params, setParams] = useSearchParams();
  const navigate = useNavigate();

  const q = params.get("q") ?? "";
  const rawRole = params.get("role") ?? "";
  const selectedRoles = rawRole
    .split(",")
    .map((s) => s.trim())
    .filter((r) => ROLES.includes(r));
  const rawStatus = params.get("status") ?? "";
  const status = ACCOUNT_STATUS[rawStatus] ? rawStatus : "";
  const page = parsePage(params.get("page"));

  const [draft, setDraft] = useState(q);
  const [data, setData] = useState(null);
  const [error, setError] = useState("");
  const [retryKey, setRetryKey] = useState(0);
  const [createOpen, setCreateOpen] = useState(false);
  const [notice, setNotice] = useState("");

  useEffect(() => setDraft(q), [q]);

  useEffect(() => {
    let ignore = false;
    setData(null);
    setError("");
    api
      .get(
        "/admin/accounts" +
          toQuery({ q, role: selectedRoles, status, page, limit: LIMIT }),
      )
      .then((res) => {
        if (!ignore) setData(res);
      })
      .catch((err) => {
        if (!ignore) setError(err.message || "Không tải được danh sách tài khoản");
      });
    return () => {
      ignore = true;
    };
  }, [q, rawRole, status, page, retryKey]);

  function update(patch) {
    const next = { q, role: selectedRoles, status, page: 1, ...patch };
    setParams(
      toQuery({
        q: next.q,
        role: next.role,
        status: next.status,
        page: next.page > 1 ? next.page : null,
      }),
    );
  }

  function toggleRole(role) {
    const exists = selectedRoles.includes(role);
    const nextRoles = exists
      ? selectedRoles.filter((r) => r !== role)
      : [...selectedRoles, role];
    update({ role: nextRoles });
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
    body = <div className="state">Không có tài khoản nào</div>;
  } else {
    body = (
      <div className="acc-scroll">
        <table className="t acc-table">
          <thead>
            <tr>
              <th>Họ tên</th>
              <th>Email</th>
              <th>SĐT</th>
              <th>Vai trò</th>
              <th>Trạng thái</th>
              <th>Ngày tạo</th>
            </tr>
          </thead>
          <tbody>
            {data.items.map((row) => {
              const st = ACCOUNT_STATUS[row.status];
              return (
                <tr
                  key={row.id}
                  tabIndex={0}
                  className="acc-row"
                  onClick={() => navigate(`/admin/accounts/${row.id}`)}
                  onKeyDown={(e) => {
                    if (e.key === "Enter" || e.key === " ") {
                      e.preventDefault();
                      navigate(`/admin/accounts/${row.id}`);
                    }
                  }}
                >
                  <td>
                    <b>{row.fullName}</b>
                    {row.mustChangePassword && (
                      <span className="acc-temp-tag">Mật khẩu tạm</span>
                    )}
                  </td>
                  <td>{row.email}</td>
                  <td>{row.phone || "—"}</td>
                  <td>{ROLE_LABEL[row.role] ?? row.role}</td>
                  <td>
                    <span
                      className={`status-badge status-badge--${st?.tone ?? "neutral"}`}
                      title={row.status === "LOCKED" ? row.lockedReason || "" : undefined}
                    >
                      {st?.label ?? row.status}
                    </span>
                  </td>
                  <td>{formatDateTime(row.createdAt)}</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    );
  }

  return (
    <div className="acc-page">
      <div className="acc-head">
        <h1>Tài khoản</h1>
        <button type="button" className="btn pri" onClick={() => setCreateOpen(true)}>
          Tạo tài khoản
        </button>
      </div>

      {notice && <p className="acc-notice">{notice}</p>}

      <div className="card acc-card">
        <div className="card__body" style={{ display: "grid", gap: 14 }}>
          <div className="acc-toolbar">
            <form className="acc-search" role="search" onSubmit={handleSearch}>
              <input
                className="inp"
                type="search"
                aria-label="Tìm tài khoản"
                placeholder="Tìm họ tên, email, SĐT..."
                value={draft}
                onChange={(e) => setDraft(e.target.value)}
              />
              <button type="submit" className="btn">
                Tìm
              </button>
            </form>

            <div className="acc-chips" role="group" aria-label="Lọc vai trò">
              {ROLES.map((r) => {
                const active = selectedRoles.includes(r);
                return (
                  <button
                    key={r}
                    type="button"
                    aria-pressed={active}
                    className={`acc-chip${active ? " is-on" : ""}`}
                    onClick={() => toggleRole(r)}
                  >
                    {ROLE_LABEL[r]}
                  </button>
                );
              })}
            </div>

            <label className="acc-select-field">
              Trạng thái
              <select
                className="inp"
                value={status}
                onChange={(e) => update({ status: e.target.value })}
              >
                <option value="">Tất cả</option>
                <option value="ACTIVE">Hoạt động</option>
                <option value="LOCKED">Đã khóa</option>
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
          onChange={(nextPage) => setParams(toQuery({ q, role: selectedRoles, status, page: nextPage > 1 ? nextPage : null }))}
        />
      )}

      <CreateAccountModal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        onCreated={(_acc, msg) => {
          if (msg) setNotice(msg);
          if (page !== 1) {
            setParams(toQuery({ q, role: selectedRoles, status, page: null }));
          } else {
            setRetryKey((k) => k + 1);
          }
        }}
      />
    </div>
  );
}
