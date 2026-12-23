import { useCallback, useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { api } from "../../api/client.js";
import OrderStatusBadge from "../../components/OrderStatusBadge.jsx";
import StatCard from "../../components/dashboard/StatCard.jsx";
import { formatDate, formatDateShort } from "../../utils/dates.js";
import { formatVND } from "../../utils/format.js";
import {
  MAINTENANCE_STATUS,
  MAINTENANCE_TYPE,
  isAwaitingPickupPayment,
} from "../../utils/orders.js";
import "../../styles/dashboard-home.css";

function OrderSection({ title, items = [], totalCount = 0, seeAllTo, overdueMode = false, navigate }) {
  const truncated = totalCount > items.length;
  return (
    <section className="card dh-card">
      <div className="cardh">
        <h2>{title}</h2>
        {truncated && (
          <div className="dh-cardh-meta">
            <span>
              Đang hiện {items.length}/{totalCount}
            </span>
            <Link className="dh-link" to={seeAllTo}>
              Xem tất cả
            </Link>
          </div>
        )}
      </div>

      {items.length === 0 ? (
        <div className="state">Không có đơn nào</div>
      ) : (
        <div className="dh-scroll">
          <table className="t">
            <thead>
              <tr>
                <th>Mã đơn</th>
                <th>Khách</th>
                <th>Ngày thuê</th>
                <th>Trạng thái</th>
                {overdueMode && (
                  <>
                    <th>Quá hạn</th>
                    <th className="r">Phí dự kiến</th>
                  </>
                )}
              </tr>
            </thead>
            <tbody>
              {items.map((order) => (
                <tr
                  key={order.id}
                  className="dh-row-click"
                  onClick={() => navigate(`/staff/orders/${order.id}`)}
                >
                  <td>
                    <Link
                      className="dh-link"
                      to={`/staff/orders/${order.id}`}
                      onClick={(e) => e.stopPropagation()}
                    >
                      {order.code}
                    </Link>
                  </td>
                  <td>
                    {order.customerName}
                    {order.customerPhone && <span className="sub">{order.customerPhone}</span>}
                  </td>
                  <td>
                    {formatDateShort(order.startDate)} – {formatDateShort(order.endDate)}
                  </td>
                  <td>
                    <OrderStatusBadge
                      status={order.status}
                      awaitingPickup={isAwaitingPickupPayment(order)}
                    />
                  </td>
                  {overdueMode && (
                    <>
                      <td className="dh-late">Trễ {order.lateDays} ngày</td>
                      <td className="r num">{formatVND(order.estimatedLateFee ?? 0)}</td>
                    </>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}

export default function StaffHomePage() {
  const navigate = useNavigate();
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const load = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const res = await api.get("/staff/dashboard");
      setData(res);
    } catch (err) {
      setError(err?.message || "Không tải được tổng quan nhân viên");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const c = data?.counts;

  return (
    <div className="dh-page">
      <div className="dh-head">
        <div>
          <h1>Tổng quan</h1>
          {data?.today && <span className="dh-sub">Ngày {formatDate(data.today)}</span>}
        </div>
        <div className="dh-shortcuts">
          <Link className="btn pri" to="/staff/walk-in">
            Tạo đơn tại quầy
          </Link>
          <Link className="btn" to="/staff/timeline">
            Lịch tồn kho
          </Link>
          <Link className="btn" to="/staff/maintenance">
            Bảo trì
          </Link>
        </div>
      </div>

      {loading ? (
        <div className="card">
          <div className="state" role="status">
            Đang tải...
          </div>
        </div>
      ) : error ? (
        <div className="card">
          <div className="card__body">
            <div className="form-alert" role="alert" style={{ marginBottom: 10 }}>
              {error}
            </div>
            <button type="button" className="btn" onClick={load}>
              Thử lại
            </button>
          </div>
        </div>
      ) : (
        <>
          <div className="dh-kpis">
            <StatCard
              label="Nhận hôm nay"
              value={c?.pickupsToday ?? 0}
              to="/staff/orders?tab=confirmed&sort=pickup"
            />
            <StatCard
              label="Trả hôm nay"
              value={c?.returnsToday ?? 0}
              to="/staff/orders?tab=renting&sort=pickup"
            />
            <StatCard
              label="Quá hạn"
              value={c?.overdue ?? 0}
              tone="danger"
              to="/staff/orders?tab=renting"
            />
            <StatCard label="Sắp trả" value={c?.dueSoon ?? 0} to="/staff/orders?tab=renting" />
            <StatCard
              label="Chờ thanh toán"
              value={c?.pendingPayment ?? 0}
              to="/staff/orders?tab=pending"
            />
            <StatCard
              label="COD chưa thu"
              value={c?.codUnpaid ?? 0}
              to="/staff/orders?tab=confirmed"
            />
            <StatCard label="Chờ giặt" value={c?.cleaningOpen ?? 0} to="/staff/maintenance" />
            <StatCard
              label="Chờ sửa"
              value={c?.repairOpen ?? 0}
              sub={
                (c?.maintenanceOverdue ?? 0) > 0
                  ? `${c.maintenanceOverdue} quá hạn`
                  : undefined
              }
              to="/staff/maintenance"
            />
          </div>

          <OrderSection
            title="Nhận hôm nay"
            items={data.pickupsToday}
            totalCount={c?.pickupsToday ?? 0}
            seeAllTo="/staff/orders?tab=confirmed&sort=pickup"
            navigate={navigate}
          />

          <OrderSection
            title="Trả hôm nay"
            items={data.returnsToday}
            totalCount={c?.returnsToday ?? 0}
            seeAllTo="/staff/orders?tab=renting&sort=pickup"
            navigate={navigate}
          />

          <OrderSection
            title="Quá hạn"
            items={data.overdue}
            totalCount={c?.overdue ?? 0}
            seeAllTo="/staff/orders?tab=renting"
            overdueMode
            navigate={navigate}
          />

          <OrderSection
            title="Sắp trả"
            items={data.dueSoon}
            totalCount={c?.dueSoon ?? 0}
            seeAllTo="/staff/orders?tab=renting"
            navigate={navigate}
          />

          <section className="card dh-card">
            <div className="cardh">
              <h2>Bảo trì sắp tới hạn</h2>
            </div>
            {!data.maintenanceDue?.length ? (
              <div className="state">Không có phiếu nào</div>
            ) : (
              <div className="dh-scroll">
                <table className="t">
                  <thead>
                    <tr>
                      <th>Mã tem</th>
                      <th>Sản phẩm</th>
                      <th>Loại</th>
                      <th>Trạng thái</th>
                      <th>Hạn</th>
                    </tr>
                  </thead>
                  <tbody>
                    {data.maintenanceDue.map((t) => {
                      const typeInfo = MAINTENANCE_TYPE[t.type];
                      const statusInfo = MAINTENANCE_STATUS[t.status];
                      const qUrl = `/staff/maintenance?q=${encodeURIComponent(t.itemCode || "")}`;
                      return (
                        <tr
                          key={t.id}
                          className="dh-row-click"
                          onClick={() => navigate(qUrl)}
                        >
                          <td>
                            <Link
                              className="dh-link"
                              to={qUrl}
                              onClick={(e) => e.stopPropagation()}
                            >
                              {t.itemCode}
                            </Link>
                          </td>
                          <td>{t.productName}</td>
                          <td>{typeInfo?.label ?? t.type}</td>
                          <td>{statusInfo?.label ?? t.status}</td>
                          <td>{t.dueDate ? formatDateShort(t.dueDate) : "—"}</td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </>
      )}
    </div>
  );
}
