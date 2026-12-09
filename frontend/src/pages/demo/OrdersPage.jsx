import { useNavigate } from "react-router-dom";
import { useDemo } from "../../demo/DemoContext.jsx";
import { formatVND } from "../../utils/format.js";

export default function OrdersPage() {
  const navigate = useNavigate();
  const { orders, setOrderStatus } = useDemo();

  return (
    <main className="container flow-page">
      <div className="flow-heading">
        <span className="flow-kicker">TÀI KHOẢN CỦA BẠN</span>
        <h1>Đơn thuê</h1>
        <p>Theo dõi lịch thuê và trạng thái đơn.</p>
      </div>
      {orders.length === 0 ? (
        <div className="flow-empty">
          <h2>Chưa có đơn thuê</h2>
          <p>Chọn trang phục để bắt đầu thuê.</p>
          <button className="btn-primary" onClick={() => navigate("/products")}>Xem trang phục</button>
        </div>
      ) : (
        <div className="flow-list">
          {orders.map((order) => (
            <article className="flow-row" key={order.id}>
              <div>
                <small>{order.id}</small>
                <h3>{order.name}</h3>
                <p>{order.from} – {order.to} · {order.days} ngày</p>
              </div>
              <div>
                <b>{formatVND(order.fee)}</b>
                <small>Cọc {formatVND(order.deposit)}</small>
              </div>
              <span className="flow-status">{order.status}</span>
              {order.status === "Chờ thanh toán" && (
                <button className="btn-primary" onClick={() => setOrderStatus(order.id, "Đã xác nhận")}>Thanh toán QR</button>
              )}
            </article>
          ))}
        </div>
      )}
    </main>
  );
}
