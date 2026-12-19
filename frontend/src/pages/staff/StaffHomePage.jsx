import { useCallback, useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { api } from "../../api/client.js";
import OrderStatusBadge from "../../components/OrderStatusBadge.jsx";
import { formatDateShort } from "../../utils/dates.js";
import { formatVND } from "../../utils/format.js";
import { isAwaitingPickupPayment } from "../../utils/orders.js";
import "../../styles/forms.css";
import "../../styles/staff-orders.css";

export default function StaffHomePage({ isAdmin = false }) {
  const navigate = useNavigate();
  const [orders, setOrders] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const loadOrders = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const res = await api.get("/staff/orders?status=PENDING_PAYMENT,CONFIRMED&sort=pickup&limit=5");
      setOrders(Array.isArray(res?.items) ? res.items : []);
    } catch (err) {
      setError(err?.message || "Không tải được danh sách đơn cần xử lý");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadOrders();
  }, [loadOrders]);

  return (
    <div className="so-page">
      <div className="ph">
        <h1>{isAdmin ? "Tổng quan cửa hàng" : "Tổng quan"}</h1>
      </div>

      <section className="card">
        <div className="cardh">
          <h2>Đơn cần xử lý</h2>
        </div>

        {loading ? (
          <div className="state">
            <b>Đang tải...</b>
          </div>
        ) : error ? (
          <div className="card__body">
            <div className="form-alert" role="alert" style={{ marginBottom: 12 }}>
              {error}
            </div>
            <button type="button" className="btn" onClick={loadOrders}>
              Thử lại
            </button>
          </div>
        ) : orders.length === 0 ? (
          <div className="state">
            <b>Không có đơn cần xử lý</b>
          </div>
        ) : (
          <div className="so-table-wrap">
            <table className="t">
              <thead>
                <tr>
                  <th>Mã</th>
                  <th>Khách</th>
                  <th>Nhận – Trả</th>
                  <th className="r">Số món</th>
                  <th className="r">Tổng</th>
                  <th>Trạng thái</th>
                </tr>
              </thead>
              <tbody>
                {orders.map((order) => (
                  <tr
                    key={order.id}
                    className="so-row-click"
                    onClick={() => navigate(`/staff/orders/${order.id}`)}
                  >
                    <td>
                      <Link
                        to={`/staff/orders/${order.id}`}
                        onClick={(e) => e.stopPropagation()}
                      >
                        <b>{order.code}</b>
                      </Link>
                    </td>
                    <td>
                      {order.customerName}
                      <span className="sub">{order.customerPhone}</span>
                    </td>
                    <td>
                      {formatDateShort(order.startDate)} – {formatDateShort(order.endDate)}
                    </td>
                    <td className="r num">{order.itemCount}</td>
                    <td className="r num">{formatVND(order.totalAmount)}</td>
                    <td>
                      <OrderStatusBadge status={order.status} awaitingPickup={isAwaitingPickupPayment(order)} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      <section className="card">
        <div className="cardh">
          <h2>Lối tắt</h2>
        </div>
        <div className="card__body so-shortcuts">
          <Link className="btn" to="/staff/orders">
            Đơn thuê
          </Link>
          <Link className="btn" to="/staff/inventory">
            Kho đồ
          </Link>
          <Link className="btn" to="/staff/products">
            Sản phẩm
          </Link>
          {isAdmin && (
            <Link className="btn" to="/admin/catalog">
              Danh mục &amp; dịp
            </Link>
          )}
        </div>
      </section>
    </div>
  );
}
