import { useNavigate } from "react-router-dom";
import { today, useDemo } from "../../demo/DemoContext.jsx";
import { formatVND } from "../../utils/format.js";

export default function ProductsPage() {
  const navigate = useNavigate();
  const { items, query, setQuery, category, setCategory, from, setFrom, to, setTo } = useDemo();

  const filtered = items.filter(
    (item) =>
      (category === "Tất cả" || item.category === category) &&
      (!query || item.name.toLowerCase().includes(query.toLowerCase())) &&
      item.status === "available"
  );

  return (
    <main className="container flow-page">
      <div className="flow-heading">
        <span className="flow-kicker">BỘ SƯU TẬP RENTWEAR</span>
        <h1>Trang phục cho dịp của bạn</h1>
        <p>Lọc theo danh mục và tìm tên trang phục.</p>
      </div>
      <div className="flow-toolbar">
        <input value={query} onChange={(event) => setQuery(event.target.value)} placeholder="Tìm váy cưới, vest, áo dài..." />
        <select value={category} onChange={(event) => setCategory(event.target.value)}>
          {["Tất cả", ...new Set(items.map((item) => item.category))].map((value) => <option key={value}>{value}</option>)}
        </select>
        <label>Nhận <input type="date" min={today()} value={from} onChange={(event) => setFrom(event.target.value)} /></label>
        <label>Trả <input type="date" min={from || today()} value={to} onChange={(event) => setTo(event.target.value)} /></label>
      </div>
      <div className="grid-4 flow-products">
        {filtered.map((item) => (
          <article className="product" key={item.id}>
            <button className="product__media flow-product-art" onClick={() => navigate(`/product?id=${item.id}`)} aria-label={`Xem ${item.name}`}>
              <span>◈</span>
            </button>
            <div className="product__body">
              <h3>{item.name}</h3>
              <span className="product__meta">Size {item.size} · Cọc {formatVND(item.deposit)}</span>
              <span className="product__stock">Sẵn sàng</span>
              <div className="price-box">
                <small>Thuê theo ngày</small>
                <span className="price-box__price">{formatVND(item.price)}</span>
              </div>
              <button className="btn-primary flow-card-button" onClick={() => navigate(`/product?id=${item.id}`)}>Xem chi tiết</button>
            </div>
          </article>
        ))}
      </div>
      {filtered.length === 0 && <p className="status-text">Không có sản phẩm phù hợp với bộ lọc.</p>}
    </main>
  );
}
