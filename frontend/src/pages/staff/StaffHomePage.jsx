import { useDemo } from "../../demo/DemoContext.jsx";
import { formatVND } from "../../utils/format.js";

export default function StaffHomePage() {
  const { orders, items, setOrderStatus, setItems } = useDemo();
  const availableCount = items.filter((item) => item.status === "available").length;
  const rentedCount = items.filter((item) => item.status === "rented").length;

  return (
    <>
      <div className="ph">
        <h1>Tổng quan</h1>
      </div>

      <div className="statline">
        <span>
          <b>{orders.length}</b> đơn thuê
        </span>
        <span>
          <b>{availableCount}</b> trang phục sẵn sàng
        </span>
        <span>
          <b>{rentedCount}</b> đang thuê
        </span>
      </div>

      <section className="card">
        <div className="cardh">
          <h2>Đơn thuê</h2>
        </div>

        {orders.length > 0 ? (
          <table className="t">
            <thead>
              <tr>
                <th>Mã đơn</th>
                <th>Trang phục</th>
                <th>Ngày thuê</th>
                <th className="r">Phí thuê</th>
                <th className="r">Cọc</th>
                <th>Trạng thái</th>
              </tr>
            </thead>
            <tbody>
              {orders.map((order) => (
                <tr key={order.id}>
                  <td>
                    <b>{order.id}</b>
                    {order.createdAt && <span className="sub">{order.createdAt}</span>}
                  </td>
                  <td>{order.name}</td>
                  <td>
                    {order.from} – {order.to}
                    <span className="sub">{order.days} ngày</span>
                  </td>
                  <td className="r num">{formatVND(order.fee)}</td>
                  <td className="r num">{formatVND(order.deposit)}</td>
                  <td>
                    <select
                      className="inp sm"
                      value={order.status}
                      onChange={(event) => setOrderStatus(order.id, event.target.value)}
                    >
                      <option>Chờ thanh toán</option>
                      <option>Đã xác nhận</option>
                      <option>Đã nhận đồ</option>
                      <option>Đã trả đồ</option>
                    </select>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        ) : (
          <div className="state">
            <b>Chưa có đơn thuê</b>
            <p>Đơn khách đặt sẽ hiện ở đây.</p>
          </div>
        )}
      </section>

      <section className="card" style={{ marginTop: 16 }}>
        <div className="cardh">
          <h2>Tình trạng kho</h2>
        </div>

        <table className="t">
          <thead>
            <tr>
              <th>Trang phục</th>
              <th>Size</th>
              <th className="r">Giá/ngày</th>
              <th>Tình trạng</th>
            </tr>
          </thead>
          <tbody>
            {items.map((item) => (
              <tr key={item.id}>
                <td>
                  <b>{item.name}</b>
                </td>
                <td>{item.size}</td>
                <td className="r num">{formatVND(item.price)}</td>
                <td>
                  <select
                    className="inp sm"
                    value={item.status}
                    onChange={(event) =>
                      setItems((all) =>
                        all.map((entry) =>
                          entry.id === item.id ? { ...entry, status: event.target.value } : entry
                        )
                      )
                    }
                  >
                    <option value="available">Sẵn sàng</option>
                    <option value="rented">Đang thuê</option>
                    <option value="cleaning">Đang giặt</option>
                    <option value="repair">Đang sửa</option>
                  </select>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </section>
    </>
  );
}
