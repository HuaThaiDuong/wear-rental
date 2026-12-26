import { useEffect, useMemo, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import Modal from "../../components/Modal.jsx";
import { addDays, formatDate, readDate, todayVN } from "../../utils/dates.js";
import { FITTING_STATUS } from "../../utils/orders.js";
import { toQuery } from "../../utils/query.js";
import "../../styles/fitting.css";

const STATUS_FILTERS = [
  { value: "", label: "Tất cả trạng thái" },
  { value: "BOOKED", label: "Đã đặt" },
  { value: "DONE", label: "Đã thử" },
  { value: "NO_SHOW", label: "Không tới" },
  { value: "CANCELLED", label: "Đã hủy" },
];

export default function StaffFittingsPage() {
  const [params, setParams] = useSearchParams();
  const date = readDate(params.get("date")) ?? todayVN();
  const status = STATUS_FILTERS.some((s) => s.value === params.get("status"))
    ? params.get("status")
    : "";
  const q = params.get("q") ?? "";

  const [draftQ, setDraftQ] = useState(q);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [reloadKey, setReloadKey] = useState(0);

  const [busyId, setBusyId] = useState(null);
  const [actionError, setActionError] = useState("");

  // Modal hủy của nhân viên
  const [cancelTarget, setCancelTarget] = useState(null);
  const [cancelReason, setCancelReason] = useState("");
  const [cancelError, setCancelError] = useState("");
  const [cancelling, setCancelling] = useState(false);

  useEffect(() => {
    setDraftQ(q);
  }, [q]);

  useEffect(() => {
    let ignore = false;
    setLoading(true);
    setError("");
    api
      .get(
        `/staff/fittings${toQuery({
          from: date,
          to: date,
          status,
          q,
          page: 1,
          limit: 100,
        })}`,
      )
      .then((res) => {
        if (!ignore) setData(res);
      })
      .catch((err) => {
        if (!ignore) setError(err?.message || "Không tải được danh sách lịch thử");
      })
      .finally(() => {
        if (!ignore) setLoading(false);
      });
    return () => {
      ignore = true;
    };
  }, [date, status, q, reloadKey]);

  function updateParams(patch) {
    const next = { date, status, q, ...patch };
    setParams(
      toQuery({
        date: next.date,
        status: next.status || undefined,
        q: next.q || undefined,
      }),
    );
  }

  function replaceRow(updated) {
    setData((prev) =>
      prev
        ? {
            ...prev,
            items: prev.items.map((row) => (row.id === updated.id ? updated : row)),
          }
        : prev,
    );
  }

  async function runFinish(id, action) {
    if (busyId != null) return;
    setBusyId(id);
    setActionError("");
    try {
      const updated = await api.post(`/staff/fittings/${id}/${action}`, {});
      replaceRow(updated);
    } catch (err) {
      setActionError(err?.message || "Không cập nhật được trạng thái lịch thử");
    } finally {
      setBusyId(null);
    }
  }

  async function submitCancel() {
    if (!cancelTarget || cancelling) return;
    const trimmed = cancelReason.trim();
    if (trimmed.length < 3 || trimmed.length > 255) {
      setCancelError("Vui lòng ghi lý do hủy (3–255 ký tự)");
      return;
    }
    setCancelling(true);
    setCancelError("");
    try {
      const updated = await api.post(`/staff/fittings/${cancelTarget.id}/cancel`, {
        reason: trimmed,
      });
      replaceRow(updated);
      setCancelTarget(null);
      setCancelReason("");
    } catch (err) {
      setCancelError(err?.message || "Không hủy được lịch thử");
    } finally {
      setCancelling(false);
    }
  }

  const grouped = useMemo(() => {
    const map = new Map();
    for (const item of data?.items ?? []) {
      const key = item.timeLabel || `${item.hour}:00`;
      if (!map.has(key)) map.set(key, []);
      map.get(key).push(item);
    }
    return Array.from(map.entries());
  }, [data?.items]);

  return (
    <div>
      <div className="toolbar sf-toolbar">
        <div className="sf-date-nav">
          <button
            type="button"
            className="btn"
            aria-label="Ngày trước"
            onClick={() => updateParams({ date: addDays(date, -1) })}
          >
            ‹
          </button>
          <input
            type="date"
            className="inp sf-date-input"
            aria-label="Chọn ngày"
            value={date}
            onChange={(e) => {
              const d = readDate(e.target.value);
              if (d) updateParams({ date: d });
            }}
          />
          <button
            type="button"
            className="btn"
            aria-label="Ngày sau"
            onClick={() => updateParams({ date: addDays(date, 1) })}
          >
            ›
          </button>
          <button
            type="button"
            className="btn"
            onClick={() => updateParams({ date: todayVN() })}
          >
            Hôm nay
          </button>
        </div>

        <select
          className="inp sf-status-select"
          aria-label="Lọc theo trạng thái"
          value={status}
          onChange={(e) => updateParams({ status: e.target.value })}
        >
          {STATUS_FILTERS.map((opt) => (
            <option key={opt.value} value={opt.value}>
              {opt.label}
            </option>
          ))}
        </select>

        <form
          className="sf-search"
          onSubmit={(e) => {
            e.preventDefault();
            updateParams({ q: draftQ.trim() });
          }}
        >
          <input
            type="search"
            className="inp"
            value={draftQ}
            maxLength={100}
            aria-label="Tìm theo tên hoặc SĐT"
            placeholder="Tìm tên khách hoặc SĐT..."
            onChange={(e) => setDraftQ(e.target.value)}
          />
          <button type="submit" className="btn">
            Tìm
          </button>
        </form>
      </div>

      {actionError && (
        <div className="form-alert" role="alert" style={{ marginBottom: 14 }}>
          {actionError}
        </div>
      )}

      {loading && data === null && !error ? (
        <div className="card">
          <div className="card__body">Đang tải...</div>
        </div>
      ) : error ? (
        <div className="card">
          <div className="card__body">
            <div className="form-alert" role="alert">
              {error}
            </div>
            <button
              type="button"
              className="btn"
              style={{ marginTop: 10 }}
              onClick={() => setReloadKey((k) => k + 1)}
            >
              Thử lại
            </button>
          </div>
        </div>
      ) : grouped.length === 0 ? (
        <div className="card">
          <div className="card__body empty">Không có lịch thử nào trong ngày này</div>
        </div>
      ) : (
        <div className="sf-groups">
          {grouped.map(([timeLabel, list]) => (
            <section className="card" key={timeLabel}>
              <div className="cardh sf-group-head">
                <strong>
                  {timeLabel} · {formatDate(date)}
                </strong>
                <span className="sf-row__meta">{list.length} lịch</span>
              </div>
              <div className="card__body sf-rows">
                {list.map((f) => {
                  const st = FITTING_STATUS[f.status] ?? { label: f.status, tone: "neutral" };
                  const rowBusy = busyId === f.id;
                  return (
                    <div className="sf-row" key={f.id}>
                      <div className="sf-row__top">
                        <div className="sf-row__cust">
                          <strong>{f.customerName}</strong> · {f.customerPhone}
                          {f.customerEmail ? (
                            <span className="sf-row__meta"> ({f.customerEmail})</span>
                          ) : null}
                        </div>
                        <span className={`status-badge status-badge--${st.tone}`}>{st.label}</span>
                      </div>

                      <div className="fit-my-card__items">
                        {(f.items ?? []).map((item) => (
                          <div className="fit-my-card__item" key={`${f.id}-${item.productId}`}>
                            <span>
                              {item.productName}{" "}
                              <span className="sf-row__meta">
                                ({item.size ? `Size ${item.size}` : "Chưa chọn size"})
                              </span>
                            </span>
                          </div>
                        ))}
                      </div>

                      {f.note && <div className="sf-row__meta">Ghi chú: {f.note}</div>}
                      {f.status === "CANCELLED" && f.cancelReason && (
                        <div className="sf-row__meta">Lý do hủy: {f.cancelReason}</div>
                      )}
                      {f.handledByName && (
                        <div className="sf-row__meta">Xử lý bởi: {f.handledByName}</div>
                      )}

                      {(f.canFinish || f.status === "BOOKED") && (
                        <div className="sf-row__actions">
                          {f.canFinish && (
                            <>
                              <button
                                type="button"
                                className="btn pri"
                                disabled={rowBusy}
                                onClick={() => runFinish(f.id, "done")}
                              >
                                Đã thử
                              </button>
                              <button
                                type="button"
                                className="btn"
                                disabled={rowBusy}
                                onClick={() => runFinish(f.id, "no-show")}
                              >
                                Không tới
                              </button>
                            </>
                          )}
                          {f.status === "BOOKED" && (
                            <button
                              type="button"
                              className="btn bad"
                              disabled={rowBusy}
                              onClick={() => {
                                setCancelError("");
                                setCancelReason("");
                                setCancelTarget(f);
                              }}
                            >
                              Hủy
                            </button>
                          )}
                        </div>
                      )}
                    </div>
                  );
                })}
              </div>
            </section>
          ))}
        </div>
      )}

      <Modal
        open={Boolean(cancelTarget)}
        title="Hủy lịch thử đồ"
        onClose={() => {
          if (!cancelling) setCancelTarget(null);
        }}
        footer={
          <>
            <button
              type="button"
              className="rental-btn"
              disabled={cancelling}
              onClick={() => setCancelTarget(null)}
            >
              Đóng
            </button>
            <button
              type="button"
              className="rental-btn rental-btn--primary"
              disabled={cancelling}
              onClick={submitCancel}
            >
              {cancelling ? "Đang hủy..." : "Xác nhận hủy"}
            </button>
          </>
        }
      >
        <div className="fit-field">
          <label htmlFor="staff-fitting-cancel-reason">
            Lý do hủy (3–255 ký tự)
          </label>
          <textarea
            id="staff-fitting-cancel-reason"
            rows={3}
            maxLength={255}
            value={cancelReason}
            placeholder="Nhập lý do hủy gửi tới khách..."
            onChange={(e) => {
              setCancelReason(e.target.value);
              if (cancelError) setCancelError("");
            }}
          />
          {cancelError && <span className="field-error">{cancelError}</span>}
        </div>
      </Modal>
    </div>
  );
}
