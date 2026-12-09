import { useNavigate, useSearchParams } from "react-router-dom";
import { today, useDemo } from "../../demo/DemoContext.jsx";
import { formatVND } from "../../utils/format.js";

export default function ProductDetailPage() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const { items, setItems, setOrders, from, setFrom, to, setTo, notify } = useDemo();

  const productId = Number(searchParams.get("id")) || 1;
  const selectedProduct = items.find((item) => item.id === productId) || items[0];

  const makeBooking = () => {
    if (!from || !to || to < from) return notify("Vui lòng chọn ngày nhận và ngày trả hợp lệ.");
    const days = Math.max(1, Math.ceil((new Date(to) - new Date(from)) / 86400000) + 1);
    const order = {
      id: `RW-${Date.now().toString().slice(-6)}`,
      itemId: selectedProduct.id,
      name: selectedProduct.name,
      from,
      to,
      days,
      fee: days * selectedProduct.price,
      deposit: selectedProduct.deposit,
      status: "Chờ thanh toán",
    };
    setOrders((all) => [order, ...all]);
    setItems((all) => all.map((item) => (item.id === selectedProduct.id ? { ...item, status: "rented" } : item)));
    navigate("/orders");
  };

  if (!selectedProduct) return null;

  return (
    <main className="container flow-page">
      <button className="flow-link" onClick={() => navigate("/products")}>← Quay lại danh mục</button>
      <section className="flow-detail">
        <div className="flow-detail-art"><span>◈</span></div>
        <div>
          <span className="flow-kicker">{selectedProduct.category}</span>
          <h1>{selectedProduct.name}</h1>
          <p>Size {selectedProduct.size}. Trang phục được kiểm tra và vệ sinh trước mỗi lần cho thuê.</p>
          <p className="product__stock">{selectedProduct.availability || "Sẵn sàng"}</p>
          <h2>{formatVND(selectedProduct.price)} <small>/ ngày</small></h2>
          <p>Tiền cọc: {formatVND(selectedProduct.deposit)}</p>
          <div className="flow-dates">
            <label>Ngày nhận<input type="date" min={today()} value={from} onChange={(event) => setFrom(event.target.value)} /></label>
            <label>Ngày trả<input type="date" min={from || today()} value={to} onChange={(event) => setTo(event.target.value)} /></label>
          </div>
          <button className="btn-primary" onClick={makeBooking}>Đặt thuê</button>
        </div>
      </section>
    </main>
  );
}
