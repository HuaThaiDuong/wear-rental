import { Link } from "react-router-dom";
import { useDemo } from "../../demo/DemoContext.jsx";
import { formatVND } from "../../utils/format.js";

export default function AdminHomePage() {
  const { orders, items } = useDemo();
  const revenue = orders.reduce((sum, order) => sum + order.fee, 0);

  return (
    <>
      <div className="ph">
        <h1>Tổng quan cửa hàng</h1>
      </div>

      <div className="kpis">
        <article className="kpi">
          <small>Sản phẩm</small>
          <b>{items.length}</b>
        </article>
        <article className="kpi">
          <small>Đơn thuê</small>
          <b>{orders.length}</b>
        </article>
        <article className="kpi">
          <small>Doanh thu</small>
          <b>{formatVND(revenue)}</b>
        </article>
      </div>

      <section className="card">
        <div className="cardh">
          <h2>Danh mục</h2>
        </div>
        <div className="card__body">
          <p style={{ margin: "0 0 12px" }}>
            Danh mục sản phẩm đang hiển thị trên trang chủ và danh sách đồ.
          </p>
          <Link className="btn pri sm" to="/products">
            Quản lý sản phẩm
          </Link>
        </div>
      </section>
    </>
  );
}
