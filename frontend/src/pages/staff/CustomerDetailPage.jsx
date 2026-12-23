import { useEffect, useState } from "react";
import { Link, useParams, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import OrderStatusBadge from "../../components/OrderStatusBadge.jsx";
import Pagination from "../../components/Pagination.jsx";
import RiskBadge from "../../components/RiskBadge.jsx";
import { formatDateShort } from "../../utils/dates.js";
import { formatDateTime, formatVND } from "../../utils/format.js";
import { ACCOUNT_STATUS, isAwaitingPickupPayment } from "../../utils/orders.js";
import { toQuery } from "../../utils/query.js";
import "../../styles/customers.css";
import "../../styles/rental.css";

const ORDERS_LIMIT = 10;

function parsePage(value) {
  const n = Number.parseInt(value, 10);
  return Number.isFinite(n) && n > 0 ? n : 1;
}

export default function CustomerDetailPage() {
  const { id } = useParams();
  const [params, setParams] = useSearchParams();
  const orderPage = parsePage(params.get("op"));

  const [customer, setCustomer] = useState(null);
  const [loading, setLoading] = useState(true);
  const [notFound, setNotFound] = useState(false);
  const [error, setError] = useState("");
  const [retryKey, setRetryKey] = useState(0);

  const [note, setNote] = useState("");
  const [savingNote, setSavingNote] = useState(false);
  const [noteSaved, setNoteSaved] = useState(false);
  const [noteError, setNoteError] = useState("");

  const [ordersData, setOrdersData] = useState(null);
  const [ordersError, setOrdersError] = useState("");

  useEffect(() => {
    let ignore = false;
    setLoading(true);
    setNotFound(false);
    setError("");
    api
      .get(`/staff/customers/${id}`)
      .then((res) => {
        if (ignore) return;
        setCustomer(res);
        setNote(res.staffNote ?? "");
      })
      .catch((err) => {
        if (ignore) return;
        if (err.status === 404) setNotFound(true);
        else setError(err.message || "Không tải được thông tin khách hàng");
      })
      .finally(() => {
        if (!ignore) setLoading(false);
      });
    return () => {
      ignore = true;
    };
  }, [id, retryKey]);

  useEffect(() => {
    let ignore = false;
    setOrdersData(null);
    setOrdersError("");
    api
      .get(`/staff/customers/${id}/orders` + toQuery({ page: orderPage, limit: ORDERS_LIMIT }))
      .then((res) => {
        if (!ignore) setOrdersData(res);
      })
      .catch((err) => {
        if (!ignore) setOrdersError(err.message || "Không tải được danh sách đơn");
      });
    return () => {
      ignore = true;
    };
  }, [id, orderPage, retryKey]);

  async function handleSaveNote(event) {
    event.preventDefault();
    setSavingNote(true);
    setNoteSaved(false);
    setNoteError("");
    try {
      const updated = await api.put(`/staff/customers/${id}/note`, { note });
      setCustomer(updated);
      setNote(updated.staffNote ?? "");
      setNoteSaved(true);
    } catch (err) {
      setNoteError(err.message || "Không thể lưu ghi chú");
    } finally {
      setSavingNote(false);
    }
  }

  if (loading && !customer) {
    return (
      <div className="cust-page">
        <Link className="cust-back" to="/staff/customers">
          ← Khách hàng
        </Link>
        <div className="state" role="status">Đang tải...</div>
      </div>
    );
  }

  if (notFound) {
    return (
      <div className="cust-page">
        <Link className="cust-back" to="/staff/customers">
          ← Khách hàng
        </Link>
        <div className="state">
          <p>Không tìm thấy khách hàng</p>
          <Link className="btn" to="/staff/customers">
            Về danh sách khách hàng
          </Link>
        </div>
      </div>
    );
  }

  if (error) {
    return (
      <div className="cust-page">
        <Link className="cust-back" to="/staff/customers">
          ← Khách hàng
        </Link>
        <div className="state" role="alert">
          <p>{error}</p>
          <button type="button" className="btn" onClick={() => setRetryKey((k) => k + 1)}>
            Thử lại
          </button>
        </div>
      </div>
    );
  }

  const st = ACCOUNT_STATUS[customer.status];
  const m = customer.measurements;
  const measureText = (val, unit) => (val != null ? `${val} ${unit}` : "Chưa nhập");

  return (
    <div className="cust-page">
      <Link className="cust-back" to="/staff/customers">
        ← Khách hàng
      </Link>

      <div className="cust-head">
        <h1>{customer.fullName}</h1>
        <RiskBadge risk={customer.risk} flags={customer.flags} showReasons />
      </div>

      <div className="cust-grid-2">
        <div className="card">
          <div className="cardh">
            <b>Thông tin khách hàng</b>
          </div>
          <div className="card__body cust-info-grid">
            <div className="cust-field">
              <span>Email</span>
              <b>{customer.email}</b>
            </div>
            <div className="cust-field">
              <span>Số điện thoại</span>
              <b>{customer.phone || "—"}</b>
            </div>
            <div className="cust-field">
              <span>Địa chỉ</span>
              <b>{customer.address || "—"}</b>
            </div>
            <div className="cust-field">
              <span>Ngày đăng ký</span>
              <b>{formatDateTime(customer.createdAt)}</b>
            </div>
            <div className="cust-field">
              <span>Trạng thái tài khoản</span>
              <div>
                <span className={`status-badge status-badge--${st?.tone ?? "neutral"}`}>
                  {st?.label ?? customer.status}
                </span>
              </div>
            </div>
          </div>
        </div>

        <div className="card">
          <div className="cardh">
            <b>Số đo</b>
          </div>
          <div className="card__body cust-info-grid">
            <div className="cust-field">
              <span>Chiều cao</span>
              <b>{measureText(m?.heightCm, "cm")}</b>
            </div>
            <div className="cust-field">
              <span>Cân nặng</span>
              <b>{measureText(m?.weightKg, "kg")}</b>
            </div>
            <div className="cust-field">
              <span>Vòng 1</span>
              <b>{measureText(m?.bustCm, "cm")}</b>
            </div>
            <div className="cust-field">
              <span>Vòng 2</span>
              <b>{measureText(m?.waistCm, "cm")}</b>
            </div>
            <div className="cust-field">
              <span>Vòng 3</span>
              <b>{measureText(m?.hipCm, "cm")}</b>
            </div>
          </div>
        </div>
      </div>

      <div className="cust-stats">
        <div className="cust-stat">
          <span>Hoàn tất</span>
          <b>{customer.stats?.completedCount ?? 0}</b>
        </div>
        <div className="cust-stat">
          <span>Đã hủy</span>
          <b>{customer.stats?.cancelledCount ?? 0}</b>
        </div>
        <div className="cust-stat">
          <span>Không tới nhận</span>
          <b>{customer.flags?.noShowCount ?? 0}</b>
        </div>
        <div className="cust-stat">
          <span>Trả trễ</span>
          <b>{customer.flags?.lateReturnCount ?? 0}</b>
        </div>
        <div className="cust-stat">
          <span>Hư hỏng/mất</span>
          <b>{customer.flags?.damageCount ?? 0}</b>
        </div>
        <div className="cust-stat">
          <span>Tổng phí trễ</span>
          <b>{formatVND(customer.stats?.totalLateFee ?? 0)}</b>
        </div>
        <div className="cust-stat">
          <span>Tổng phí hư hỏng</span>
          <b>{formatVND(customer.stats?.totalDamageFee ?? 0)}</b>
        </div>
      </div>

      <div className="card">
        <div className="cardh">
          <b>Ghi chú nội bộ</b>
        </div>
        <div className="card__body">
          <form className="cust-note-form" onSubmit={handleSaveNote}>
            <textarea
              rows={3}
              maxLength={1000}
              aria-label="Ghi chú nội bộ"
              value={note}
              onChange={(e) => {
                setNote(e.target.value);
                setNoteSaved(false);
                setNoteError("");
              }}
            />
            <div className="cust-note-foot">
              <span className="cust-note-meta">
                {note.length}/1000 · Khách không thấy ghi chú này
              </span>
              <div style={{ display: "flex", alignItems: "center", gap: 10 }}>
                {noteSaved && <span className="cust-note-ok">Đã lưu</span>}
                <button type="submit" className="btn pri" disabled={savingNote}>
                  {savingNote ? "Đang lưu..." : "Lưu"}
                </button>
              </div>
            </div>
            {noteError && <p className="cust-err">{noteError}</p>}
          </form>
        </div>
      </div>

      <div className="card cust-card">
        <div className="cardh">
          <b>Lịch sử đơn thuê</b>
        </div>
        <div className="card__body" style={{ display: "grid", gap: 12 }}>
          {ordersError ? (
            <div className="state" role="alert">
              <p>{ordersError}</p>
              <button type="button" className="btn" onClick={() => setRetryKey((k) => k + 1)}>
                Thử lại
              </button>
            </div>
          ) : !ordersData ? (
            <div className="state" role="status">Đang tải...</div>
          ) : !ordersData.items?.length ? (
            <div className="state">Khách chưa có đơn nào</div>
          ) : (
            <div className="cust-scroll">
              <table className="t cust-table">
                <thead>
                  <tr>
                    <th>Mã đơn</th>
                    <th>Ngày thuê</th>
                    <th>Trạng thái</th>
                    <th className="r">Tổng tiền</th>
                  </tr>
                </thead>
                <tbody>
                  {ordersData.items.map((order) => (
                    <tr key={order.id}>
                      <td>
                        <Link className="cust-code-link" to={`/staff/orders/${order.id}`}>
                          {order.code}
                        </Link>
                      </td>
                      <td>
                        {order.startDate && order.endDate
                          ? `${formatDateShort(order.startDate)} – ${formatDateShort(order.endDate)}`
                          : "—"}
                      </td>
                      <td>
                        <OrderStatusBadge
                          status={order.status}
                          awaitingPickup={isAwaitingPickupPayment(order)}
                        />
                      </td>
                      <td className="r num">{formatVND(order.totalAmount)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {ordersData && (
            <Pagination
              page={orderPage}
              totalPages={ordersData.totalPages}
              onChange={(nextOp) => setParams(toQuery({ op: nextOp > 1 ? nextOp : null }))}
            />
          )}
        </div>
      </div>
    </div>
  );
}
