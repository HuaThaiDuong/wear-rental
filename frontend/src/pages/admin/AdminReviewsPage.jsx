import { useEffect, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import Modal from "../../components/Modal.jsx";
import Pagination from "../../components/Pagination.jsx";
import Stars from "../../components/Stars.jsx";
import { formatDateTime } from "../../utils/format.js";
import { toQuery } from "../../utils/query.js";
import "../../styles/reviews.css";

export default function AdminReviewsPage() {
  const [params, setParams] = useSearchParams();
  const q = params.get("q") ?? "";
  const rating = /^[1-5]$/.test(params.get("rating") ?? "") ? params.get("rating") : "";
  const hidden = ["true", "false"].includes(params.get("hidden")) ? params.get("hidden") : "";
  const rawPage = Number(params.get("page"));
  const page = Number.isInteger(rawPage) && rawPage > 0 ? rawPage : 1;
  const [draft, setDraft] = useState(q);
  const [data, setData] = useState(null);
  const [error, setError] = useState("");
  const [retry, setRetry] = useState(0);
  const [selected, setSelected] = useState(null);
  const [reason, setReason] = useState("");
  const [modalError, setModalError] = useState("");
  const [actionError, setActionError] = useState("");
  const [busy, setBusy] = useState(null);

  useEffect(() => setDraft(q), [q]);
  useEffect(() => {
    let cancelled = false;
    setData(null);
    setError("");
    api.get("/admin/reviews" + toQuery({ q, rating, hidden, page, limit: 20 }))
      .then((result) => { if (!cancelled) setData(result); })
      .catch((err) => { if (!cancelled) setError(err.message); });
    return () => { cancelled = true; };
  }, [q, rating, hidden, page, retry]);

  useEffect(() => {
    if (!data) return;
    const lastPage = Math.max(1, data.totalPages);
    if (page > lastPage) {
      setParams(toQuery({ q, rating, hidden, page: lastPage }), { replace: true });
    }
  }, [data, page, q, rating, hidden, setParams]);
  function update(patch) {
    setParams(toQuery({ q, rating, hidden, page: 1, ...patch }));
  }

  function openHide(row) {
    setSelected(row);
    setReason("");
    setModalError("");
    setActionError("");
  }

  async function changeVisibility(row, hide) {
    if (busy !== null) return;
    const trimmed = reason.trim();
    if (hide && (trimmed.length < 3 || trimmed.length > 255)) {
      setModalError("Vui lòng ghi lý do ẩn (3–255 ký tự)");
      return;
    }
    setBusy(row.id);
    setModalError("");
    setActionError("");
    try {
      const updated = await api.patch(`/admin/reviews/${row.id}/visibility`,
        hide ? { hidden: true, reason: trimmed } : { hidden: false });
      setData((prev) => {
        if (!prev) return prev;
        const matchesFilter = hidden === "" || String(updated.hidden) === hidden;
        if (matchesFilter) {
          return { ...prev, items: prev.items.map((item) => item.id === updated.id ? updated : item) };
        }
        const items = prev.items.filter((item) => item.id !== updated.id);
        if (items.length === prev.items.length) return prev;
        const totalItems = Math.max(0, prev.totalItems - 1);
        return { ...prev, items, totalItems, totalPages: Math.ceil(totalItems / prev.limit) };
      });
      if (hide) setSelected(null);
    } catch (err) {
      if (hide) setModalError(err.message);
      else setActionError(err.message);
    } finally {
      setBusy(null);
    }
  }

  return (
    <div className="review-admin">
      <h1>Đánh giá</h1>
      <div className="card">
        <div className="review-admin__toolbar">
          <form onSubmit={(event) => { event.preventDefault(); update({ q: draft.trim() }); }}>
            <input className="inp" type="search" aria-label="Tìm đánh giá" placeholder="Sản phẩm, khách, nội dung, mã đơn"
              value={draft} onChange={(event) => setDraft(event.target.value)} />
            <button className="btn" type="submit">Tìm</button>
          </form>
          <label>Số sao
            <select className="inp" value={rating} onChange={(event) => update({ rating: event.target.value })}>
              <option value="">Tất cả</option>
              {[5, 4, 3, 2, 1].map((n) => <option key={n} value={n}>{n} sao</option>)}
            </select>
          </label>
          <label>Trạng thái
            <select className="inp" value={hidden} onChange={(event) => update({ hidden: event.target.value })}>
              <option value="">Tất cả</option>
              <option value="false">Đang hiện</option>
              <option value="true">Đã ẩn</option>
            </select>
          </label>
        </div>
        {actionError && <p className="review-error" role="alert">{actionError}</p>}
        {error ? <div className="state" role="alert"><p>{error}</p><button className="btn" type="button" onClick={() => setRetry((n) => n + 1)}>Thử lại</button></div>
          : !data ? <div className="state" role="status">Đang tải...</div>
          : !data.items?.length ? <div className="state">Không có đánh giá phù hợp</div>
          : <div className="review-admin__scroll">
            <table className="t review-admin__table">
              <thead><tr><th>Sản phẩm</th><th>Sao</th><th>Nội dung</th><th>Khách</th><th>Đơn</th><th>Ngày</th><th>Trạng thái</th><th>Thao tác</th></tr></thead>
              <tbody>{data.items.map((row) => (
                <tr key={row.id}>
                  <td><Link to={`/products/${encodeURIComponent(row.productSlug)}`}>{row.productName}</Link></td>
                  <td><Stars value={row.rating} /></td>
                  <td className="review-content">{row.content || "—"}</td>
                  <td>{row.customerName}</td>
                  <td><Link to={`/staff/orders/${row.orderId}`}>{row.orderCode}</Link></td>
                  <td>{formatDateTime(row.createdAt)}</td>
                  <td>{row.hidden ? <>
                    Đã ẩn
                    {row.hiddenReason && <small className="review-meta">{row.hiddenReason}</small>}
                    {row.hiddenByName && <small className="review-meta">Bởi {row.hiddenByName}</small>}
                  </> : "Đang hiện"}</td>
                  <td><button type="button" className="btn sm" disabled={busy !== null}
                    onClick={() => row.hidden ? changeVisibility(row, false) : openHide(row)}>
                    {row.hidden ? "Hiện lại" : "Ẩn"}
                  </button></td>
                </tr>
              ))}</tbody>
            </table>
          </div>}
      </div>
      {data && <Pagination page={page} totalPages={data.totalPages} onChange={(next) => update({ page: next })} />}
      <Modal open={Boolean(selected)} title="Ẩn đánh giá" onClose={() => { if (busy === null) setSelected(null); }}
        footer={<button type="button" className="rental-btn rental-btn--primary" disabled={busy !== null || reason.trim().length < 3 || reason.trim().length > 255}
          onClick={() => selected && changeVisibility(selected, true)}>Xác nhận ẩn</button>}>
        <div className="review-modal">
          <label htmlFor="review-hide-reason">Lý do ẩn (3–255 ký tự)</label>
          <textarea id="review-hide-reason" rows={3} maxLength={255} value={reason} onChange={(event) => setReason(event.target.value)} />
          {modalError && <p className="review-error" role="alert">{modalError}</p>}
        </div>
      </Modal>
    </div>
  );
}
