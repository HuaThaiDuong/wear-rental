import { useEffect, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import Modal from "../../components/Modal.jsx";
import Pagination from "../../components/Pagination.jsx";
import VoucherModal from "../../components/admin/VoucherModal.jsx";
import { formatDate } from "../../utils/dates.js";
import { formatVND } from "../../utils/format.js";
import { toQuery } from "../../utils/query.js";
import "../../styles/my-rentals.css";
import "../../styles/vouchers.css";

const LIMIT = 20;

const VOUCHER_STATE = {
  RUNNING: { label: "Đang chạy", tone: "success" },
  UPCOMING: { label: "Sắp mở", tone: "info" },
  EXPIRED: { label: "Hết hạn", tone: "neutral" },
  USED_UP: { label: "Hết lượt", tone: "warning" },
  PAUSED: { label: "Đã tắt", tone: "neutral" },
};

function parsePage(value) {
  const n = Number.parseInt(value, 10);
  return Number.isFinite(n) && n > 0 ? n : 1;
}

function discountLabel(v) {
  if (v.type === "PERCENT") {
    return v.maxDiscount != null
      ? `${v.value}%, tối đa ${formatVND(v.maxDiscount)}`
      : `${v.value}%`;
  }
  return formatVND(v.value);
}

export default function AdminVouchersPage() {
  const [params, setParams] = useSearchParams();
  const q = params.get("q") ?? "";
  const rawState = params.get("state") ?? "";
  const state = VOUCHER_STATE[rawState] ? rawState : "";
  const page = parsePage(params.get("page"));

  const [draft, setDraft] = useState(q);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [reloadKey, setReloadKey] = useState(0);

  const [modalOpen, setModalOpen] = useState(false);
  const [editingVoucher, setEditingVoucher] = useState(null);
  const [togglingId, setTogglingId] = useState(null);
  const [actionError, setActionError] = useState("");

  const [deleteTarget, setDeleteTarget] = useState(null);
  const [deleting, setDeleting] = useState(false);
  const [deleteError, setDeleteError] = useState("");

  useEffect(() => {
    setDraft(q);
  }, [q]);

  useEffect(() => {
    let ignore = false;
    setLoading(true);
    setData(null);
    setError("");
    api
      .get("/admin/vouchers" + toQuery({ q, state, page, limit: LIMIT }))
      .then((res) => {
        if (!ignore) setData(res);
      })
      .catch((err) => {
        if (!ignore) {
          setError(err?.message || "Không tải được danh sách mã giảm giá");
        }
      })
      .finally(() => {
        if (!ignore) setLoading(false);
      });
    return () => {
      ignore = true;
    };
  }, [q, state, page, reloadKey]);

  function update(patch) {
    const next = { q, state, page: 1, ...patch };
    setParams(
      toQuery({
        q: next.q || undefined,
        state: next.state || undefined,
        page: next.page > 1 ? next.page : undefined,
      }),
    );
  }

  async function toggleActive(row) {
    if (togglingId != null) return;
    setTogglingId(row.id);
    setActionError("");
    try {
      const updated = await api.patch(`/admin/vouchers/${row.id}/active`, {
        active: !row.active,
      });
      setData((prev) =>
        prev
          ? {
              ...prev,
              items: prev.items.map((x) => (x.id === updated.id ? updated : x)),
            }
          : prev,
      );
    } catch (err) {
      setActionError(err?.message || "Không cập nhật được trạng thái mã");
    } finally {
      setTogglingId(null);
    }
  }

  async function confirmDelete() {
    if (!deleteTarget || deleting) return;
    setDeleting(true);
    setDeleteError("");
    try {
      await api.del(`/admin/vouchers/${deleteTarget.id}`);
      const removedId = deleteTarget.id;
      setData((prev) =>
        prev
          ? {
              ...prev,
              items: prev.items.filter((x) => x.id !== removedId),
            }
          : prev,
      );
      setDeleteTarget(null);
    } catch (err) {
      setDeleteError(err?.message || "Không xóa được mã giảm giá");
    } finally {
      setDeleting(false);
    }
  }

  function handleSaved(saved, isEdit) {
    setModalOpen(false);
    setEditingVoucher(null);
    if (isEdit) {
      setData((prev) =>
        prev
          ? {
              ...prev,
              items: prev.items.map((x) => (x.id === saved.id ? saved : x)),
            }
          : prev,
      );
    } else {
      setReloadKey((k) => k + 1);
    }
  }

  return (
    <div>
      <div className="vc-head">
        <h1>Mã giảm giá</h1>
        <button
          type="button"
          className="btn pri"
          onClick={() => {
            setEditingVoucher(null);
            setModalOpen(true);
          }}
        >
          Tạo mã
        </button>
      </div>

      <div className="vc-toolbar">
        <form
          className="vc-search"
          role="search"
          onSubmit={(e) => {
            e.preventDefault();
            update({ q: draft.trim() });
          }}
        >
          <input
            type="search"
            className="inp"
            value={draft}
            maxLength={100}
            aria-label="Tìm mã hoặc tên mã giảm giá"
            placeholder="Tìm theo mã hoặc tên..."
            onChange={(e) => setDraft(e.target.value)}
          />
          <button type="submit" className="btn">
            Tìm
          </button>
        </form>

        <select
          className="inp vc-state-select"
          aria-label="Lọc theo trạng thái"
          value={state}
          onChange={(e) => update({ state: e.target.value })}
        >
          <option value="">Tất cả trạng thái</option>
          {Object.entries(VOUCHER_STATE).map(([k, v]) => (
            <option key={k} value={k}>
              {v.label}
            </option>
          ))}
        </select>
      </div>

      {actionError && (
        <div className="vc-modal-alert" role="alert">
          {actionError}
        </div>
      )}

      <div className="card">
        {loading && !error ? (
          <div className="state" role="status">
            Đang tải...
          </div>
        ) : error ? (
          <div className="state" role="alert">
            <p>{error}</p>
            <button
              type="button"
              className="btn"
              onClick={() => setReloadKey((k) => k + 1)}
            >
              Thử lại
            </button>
          </div>
        ) : !data?.items?.length ? (
          <div className="state">Chưa có mã giảm giá nào</div>
        ) : (
          <div className="vc-scroll">
            <table className="t vc-table">
              <thead>
                <tr>
                  <th>Mã</th>
                  <th>Tên</th>
                  <th className="vc-nowrap">Giảm</th>
                  <th>Điều kiện</th>
                  <th className="vc-nowrap">Thời gian</th>
                  <th className="r vc-nowrap">Đã dùng</th>
                  <th className="r vc-nowrap">Đã giảm</th>
                  <th className="vc-nowrap">Trạng thái</th>
                  <th className="vc-act">Thao tác</th>
                </tr>
              </thead>
              <tbody>
                {data.items.map((row) => {
                  const st = VOUCHER_STATE[row.state] ?? {
                    label: row.state,
                    tone: "neutral",
                  };
                  return (
                    <tr key={row.id}>
                      <td>
                        <div className="vc-code-cell">
                          <span>{row.code}</span>
                          {!row.isPublic && (
                            <span className="vc-tag">Riêng</span>
                          )}
                        </div>
                      </td>
                      <td>{row.name}</td>
                      <td className="vc-nowrap">{discountLabel(row)}</td>
                      <td className="vc-cond">
                        <span>
                          {row.minRentalFee > 0
                            ? `Tiền thuê từ ${formatVND(row.minRentalFee)}`
                            : "Mọi đơn"}
                        </span>
                        <span className="vc-sub">
                          Mỗi khách {row.perUserLimit} lượt
                        </span>
                      </td>
                      <td className="vc-nowrap">
                        {formatDate(row.startDate)} – {formatDate(row.endDate)}
                      </td>
                      <td className="r num vc-nowrap">
                        {row.usageLimit != null
                          ? `${row.usedCount}/${row.usageLimit}`
                          : String(row.usedCount)}
                      </td>
                      <td className="r num vc-nowrap">{formatVND(row.totalDiscount)}</td>
                      <td className="vc-nowrap">
                        <span className={`status-badge status-badge--${st.tone}`}>
                          {st.label}
                        </span>
                      </td>
                      <td className="vc-act">
                        <div className="vc-actions">
                          <button
                            type="button"
                            className="btn sm"
                            onClick={() => {
                              setEditingVoucher(row);
                              setModalOpen(true);
                            }}
                          >
                            Sửa
                          </button>
                          <button
                            type="button"
                            className="btn sm"
                            disabled={togglingId === row.id}
                            onClick={() => toggleActive(row)}
                          >
                            {row.active ? "Tắt" : "Bật"}
                          </button>
                          <button
                            type="button"
                            className="btn sm"
                            onClick={() => {
                              setDeleteError("");
                              setDeleteTarget(row);
                            }}
                          >
                            Xóa
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {data && !loading && !error && (
        <Pagination
          page={page}
          totalPages={data.totalPages}
          onChange={(nextPage) =>
            setParams(
              toQuery({
                q: q || undefined,
                state: state || undefined,
                page: nextPage > 1 ? nextPage : undefined,
              }),
            )
          }
        />
      )}

      <VoucherModal
        open={modalOpen}
        voucher={editingVoucher}
        onClose={() => {
          setModalOpen(false);
          setEditingVoucher(null);
        }}
        onSaved={handleSaved}
      />

      <Modal
        open={Boolean(deleteTarget)}
        title="Xóa mã giảm giá"
        onClose={() => {
          if (!deleting) setDeleteTarget(null);
        }}
        footer={
          <>
            <button
              type="button"
              className="rental-btn"
              disabled={deleting}
              onClick={() => {
                if (!deleting) setDeleteTarget(null);
              }}
            >
              Đóng
            </button>
            <button
              type="button"
              className="rental-btn rental-btn--danger"
              disabled={deleting}
              onClick={confirmDelete}
            >
              {deleting ? "Đang xóa..." : "Xóa"}
            </button>
          </>
        }
      >
        {deleteError && (
          <div className="vc-modal-alert" role="alert">
            {deleteError}
          </div>
        )}
        <p style={{ margin: 0 }}>
          Bạn có chắc muốn xóa mã <strong>{deleteTarget?.code}</strong>?
        </p>
      </Modal>
    </div>
  );
}
