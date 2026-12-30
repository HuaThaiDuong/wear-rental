import { useEffect, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import ProcessPaymentModal from "../../components/admin/ProcessPaymentModal.jsx";
import Pagination from "../../components/Pagination.jsx";
import { formatDateTime, formatVND } from "../../utils/format.js";
import {
  PAYMENT_METHOD,
  PAYMENT_PURPOSE,
  PAYMENT_STATUS,
  PAYMENT_TYPE,
} from "../../utils/orders.js";
import { toQuery } from "../../utils/query.js";
import "../../styles/admin-payments.css";
import "../../styles/rental.css";

const LIMIT = 20;

function parsePage(value) {
  const n = Number.parseInt(value, 10);
  return Number.isFinite(n) && n > 0 ? n : 1;
}

export default function PaymentListPage() {
  const [params, setParams] = useSearchParams();

  const rawType = params.get("type") ?? "";
  const type = PAYMENT_TYPE[rawType] ? rawType : "";
  const rawMethod = params.get("method") ?? "";
  const method = PAYMENT_METHOD[rawMethod] ? rawMethod : "";
  const rawStatus = params.get("status") ?? "";
  const status = PAYMENT_STATUS[rawStatus] ? rawStatus : "";
  const rawPurpose = params.get("purpose") ?? "";
  const purpose = PAYMENT_PURPOSE[rawPurpose] ? rawPurpose : "";
  const from = params.get("from") ?? "";
  const to = params.get("to") ?? "";
  const q = params.get("q") ?? "";
  const page = parsePage(params.get("page"));

  const [draft, setDraft] = useState(q);
  const [data, setData] = useState(null);
  const [error, setError] = useState("");
  const [retryKey, setRetryKey] = useState(0);
  const [selectedPayment, setSelectedPayment] = useState(null);

  useEffect(() => setDraft(q), [q]);

  useEffect(() => {
    let ignore = false;
    setData(null);
    setError("");
    api
      .get(
        "/admin/payments" +
          toQuery({ type, method, status, purpose, from, to, q, page, limit: LIMIT }),
      )
      .then((res) => {
        if (!ignore) setData(res);
      })
      .catch((err) => {
        if (!ignore) setError(err.message || "Không tải được danh sách thanh toán");
      });
    return () => {
      ignore = true;
    };
  }, [type, method, status, purpose, from, to, q, page, retryKey]);

  function update(patch) {
    const next = { type, method, status, purpose, from, to, q, page: 1, ...patch };
    setParams(
      toQuery({
        type: next.type,
        method: next.method,
        status: next.status,
        purpose: next.purpose,
        from: next.from,
        to: next.to,
        q: next.q,
        page: next.page > 1 ? next.page : null,
      }),
    );
  }

  function handleSearch(event) {
    event.preventDefault();
    update({ q: draft.trim() });
  }

  const summary = data?.summary;
  const pendingTotal = summary ? (summary.pendingRefund ?? 0) + (summary.pendingCharge ?? 0) : 0;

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
    body = <div className="state">Không có khoản thanh toán nào</div>;
  } else {
    body = (
      <div className="pay-scroll">
        <table className="t pay-table">
          <thead>
            <tr>
              <th>Thời điểm</th>
              <th className="pay-nowrap">Mã đơn</th>
              <th className="pay-nowrap">Khách</th>
              <th>Loại & mục đích</th>
              <th className="pay-nowrap">Hình thức</th>
              <th className="r pay-nowrap">Số tiền</th>
              <th className="pay-nowrap">Trạng thái</th>
              <th className="pay-ref">Mã GD</th>
              <th className="pay-actor">Người tạo / xử lý</th>
              <th className="pay-act">Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {data.items.map((row) => {
              const st = PAYMENT_STATUS[row.status] ?? { label: row.status, tone: "neutral" };
              const isRefund = row.type === "REFUND";
              const canProcess = row.status === "PENDING" && ["CASH", "BANK_TRANSFER"].includes(row.method);
              const formattedTime = formatDateTime(row.createdAt);
              const spaceIdx = formattedTime.indexOf(" ");
              const datePart = spaceIdx > 0 ? formattedTime.slice(0, spaceIdx) : formattedTime;
              const timePart = spaceIdx > 0 ? formattedTime.slice(spaceIdx + 1) : "";
              return (
                <tr key={row.id}>
                  <td className="pay-time">
                    <span>{datePart}</span>
                    {timePart && <span className="pay-sub">{timePart}</span>}
                  </td>
                  <td className="pay-nowrap">
                    <Link className="pay-code" to={`/staff/orders/${row.orderId}`}>
                      {row.orderCode}
                    </Link>
                  </td>
                  <td className="pay-nowrap">{row.customerName || "—"}</td>
                  <td>
                    <b>{PAYMENT_TYPE[row.type]?.label ?? row.type}</b>
                    <span className="pay-sub">
                      {PAYMENT_PURPOSE[row.purpose]?.label ?? row.purpose}
                    </span>
                  </td>
                  <td className="pay-nowrap">{PAYMENT_METHOD[row.method]?.label ?? row.method}</td>
                  <td className={`r pay-amt ${isRefund ? "pay-amt--refund" : "pay-amt--charge"}`}>
                    {isRefund ? `−${formatVND(row.amount)}` : formatVND(row.amount)}
                  </td>
                  <td className="pay-nowrap">
                    <span className={`status-badge status-badge--${st.tone}`}>{st.label}</span>
                  </td>
                  <td className="pay-ref" title={row.reference || undefined}>
                    {row.reference || "—"}
                  </td>
                  <td className="pay-actor">
                    <span>{row.createdByName || "—"}</span>
                    {row.processedByName && (
                      <span className="pay-sub">Xử lý: {row.processedByName}</span>
                    )}
                  </td>
                  <td className="pay-act">
                    {canProcess && (
                      <button
                        type="button"
                        className="btn sm pri"
                        onClick={() => setSelectedPayment(row)}
                      >
                        Xử lý
                      </button>
                    )}
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    );
  }

  return (
    <div className="pay-page">
      <div className="pay-head">
        <h1>Thanh toán</h1>
      </div>

      {summary && (
        <div className="pay-summary">
          <div className="pay-sum-card">
            <span>Đã thu</span>
            <b>{formatVND(summary.chargedPaid)}</b>
          </div>
          <div className="pay-sum-card">
            <span>Đã hoàn</span>
            <b>{formatVND(summary.refundedPaid)}</b>
          </div>
          <div className="pay-sum-card">
            <span>Chênh lệch</span>
            <b>{formatVND(summary.net)}</b>
          </div>
          <div className="pay-sum-card">
            <span>Đang chờ</span>
            <b>{formatVND(pendingTotal)}</b>
            <small>
              {summary.pendingRefundCount} khoản hoàn · {summary.pendingChargeCount} khoản thu
            </small>
          </div>
        </div>
      )}

      <div className="pay-tabs" role="tablist" aria-label="Lọc nhanh thanh toán">
        <button
          type="button"
          role="tab"
          aria-selected={status !== "PENDING"}
          className="pay-tab"
          onClick={() => update({ status: "" })}
        >
          Tất cả
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={status === "PENDING"}
          className="pay-tab"
          onClick={() => update({ status: "PENDING" })}
        >
          Cần xử lý
        </button>
      </div>

      <div className="card pay-card">
        <div className="card__body" style={{ display: "grid", gap: 14 }}>
          <div className="pay-toolbar">
            <form className="pay-search" role="search" onSubmit={handleSearch}>
              <input
                className="inp"
                type="search"
                aria-label="Tìm mã đơn hoặc tên khách"
                placeholder="Tìm mã đơn, tên khách..."
                value={draft}
                onChange={(e) => setDraft(e.target.value)}
              />
              <button type="submit" className="btn">
                Tìm
              </button>
            </form>

            <div className="pay-filters">
              <label className="pay-field">
              Loại
              <select
                className="inp"
                value={type}
                onChange={(e) => update({ type: e.target.value })}
              >
                <option value="">Tất cả</option>
                {Object.entries(PAYMENT_TYPE).map(([k, v]) => (
                  <option key={k} value={k}>
                    {v.label}
                  </option>
                ))}
              </select>
            </label>

            <label className="pay-field">
              Mục đích
              <select
                className="inp"
                value={purpose}
                onChange={(e) => update({ purpose: e.target.value })}
              >
                <option value="">Tất cả</option>
                {Object.entries(PAYMENT_PURPOSE).map(([k, v]) => (
                  <option key={k} value={k}>
                    {v.label}
                  </option>
                ))}
              </select>
            </label>

            <label className="pay-field">
              Trạng thái
              <select
                className="inp"
                value={status}
                onChange={(e) => update({ status: e.target.value })}
              >
                <option value="">Tất cả</option>
                {Object.entries(PAYMENT_STATUS).map(([k, v]) => (
                  <option key={k} value={k}>
                    {v.label}
                  </option>
                ))}
              </select>
            </label>

            <label className="pay-field">
              Hình thức
              <select
                className="inp"
                value={method}
                onChange={(e) => update({ method: e.target.value })}
              >
                <option value="">Tất cả</option>
                {Object.entries(PAYMENT_METHOD).map(([k, v]) => (
                  <option key={k} value={k}>
                    {v.label}
                  </option>
                ))}
              </select>
            </label>

            <label className="pay-field">
              Từ ngày
              <input
                className="inp"
                type="date"
                value={from}
                onChange={(e) => update({ from: e.target.value })}
              />
            </label>

              <label className="pay-field">
                Đến ngày
                <input
                  className="inp"
                  type="date"
                  value={to}
                  onChange={(e) => update({ to: e.target.value })}
                />
              </label>
            </div>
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
                type,
                method,
                status,
                purpose,
                from,
                to,
                q,
                page: nextPage > 1 ? nextPage : null,
              }),
            )
          }
        />
      )}

      <ProcessPaymentModal
        open={Boolean(selectedPayment)}
        payment={selectedPayment}
        onClose={() => setSelectedPayment(null)}
        onDone={(updated) => {
          setData((prev) =>
            prev
              ? { ...prev, items: prev.items.map((item) => (item.id === updated.id ? updated : item)) }
              : prev,
          );
          setSelectedPayment(null);
          setRetryKey((k) => k + 1);
        }}
      />
    </div>
  );
}
