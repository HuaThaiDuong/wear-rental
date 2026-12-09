import { useState } from "react";
import { Route, Routes, useNavigate, useSearchParams } from "react-router-dom";
import IconSprite from "./components/IconSprite.jsx";
import Header from "./components/Header.jsx";
import Footer from "./components/Footer.jsx";
import HomePage from "./pages/HomePage.jsx";
import ForbiddenPage from "./pages/ForbiddenPage.jsx";
import NotFoundPage from "./pages/NotFoundPage.jsx";
import LoginPage from "./pages/auth/LoginPage.jsx";
import RegisterPage from "./pages/auth/RegisterPage.jsx";
import ForgotPasswordPage from "./pages/auth/ForgotPasswordPage.jsx";
import ResetPasswordPage from "./pages/auth/ResetPasswordPage.jsx";
import ProfilePage from "./pages/account/ProfilePage.jsx";
import ChangePasswordPage from "./pages/account/ChangePasswordPage.jsx";
import RequireAuth from "./auth/RequireAuth.jsx";
import RequireRole from "./auth/RequireRole.jsx";
import GuestOnly from "./auth/GuestOnly.jsx";
import { POPULAR_PRODUCTS } from "./data/products.js";
import { formatVND } from "./utils/format.js";
import "./styles/flows.css";

const categoryFor = (name) => name.startsWith("Váy cưới") ? "Váy cưới" : name.startsWith("Vest") ? "Vest" : name.startsWith("Áo dài") ? "Áo dài" : "Dạ hội";
const initialStock = POPULAR_PRODUCTS.map((product) => ({ ...product, status: "available", category: categoryFor(product.name) }));
const today = () => new Date().toISOString().slice(0, 10);

export default function App() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const [items, setItems] = useState(initialStock);
  const [orders, setOrders] = useState([]);
  const [query, setQuery] = useState("");
  const [category, setCategory] = useState("Tất cả");
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const [toast, setToast] = useState("");

  const productId = Number(searchParams.get("id")) || 1;
  const notify = (message) => { setToast(message); window.setTimeout(() => setToast(""), 2300); };
  const filtered = items.filter((item) => (category === "Tất cả" || item.category === category) && (!query || item.name.toLowerCase().includes(query.toLowerCase())) && item.status === "available");
  const selectedProduct = items.find((item) => item.id === productId) || items[0];

  const makeBooking = () => {
    if (!from || !to || to < from) return notify("Vui lòng chọn ngày nhận và ngày trả hợp lệ.");
    const days = Math.max(1, Math.ceil((new Date(to) - new Date(from)) / 86400000) + 1);
    const order = { id: `RW-${Date.now().toString().slice(-6)}`, itemId: selectedProduct.id, name: selectedProduct.name, from, to, days, fee: days * selectedProduct.price, deposit: selectedProduct.deposit, status: "Chờ thanh toán" };
    setOrders((all) => [order, ...all]);
    setItems((all) => all.map((item) => item.id === selectedProduct.id ? { ...item, status: "rented" } : item));
    navigate("/orders");
  };

  const setOrderStatus = (id, status) => setOrders((all) => all.map((order) => order.id === id ? { ...order, status } : order));

  const renderProducts = () => (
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

  const renderProduct = () => selectedProduct && (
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

  const renderOrders = () => (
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

  const renderStaff = () => (
    <main className="container flow-page">
      <div className="flow-heading">
        <span className="flow-kicker">KHU VỰC NHÂN VIÊN</span>
        <h1>Quản lý đơn thuê &amp; kho</h1>
      </div>
      <section className="flow-card">
        <h2>Đơn thuê</h2>
        {orders.length ? orders.map((order) => (
          <div className="flow-row" key={order.id}>
            <div><small>{order.id}</small><h3>{order.name}</h3><p>{order.from} – {order.to}</p></div>
            <b>{formatVND(order.fee)} · cọc {formatVND(order.deposit)}</b>
            <select value={order.status} onChange={(event) => setOrderStatus(order.id, event.target.value)}>
              <option>Chờ thanh toán</option>
              <option>Đã xác nhận</option>
              <option>Đã nhận đồ</option>
              <option>Đã trả đồ</option>
            </select>
          </div>
        )) : <p className="status-text">Đơn thuê mới sẽ hiển thị tại đây.</p>}
      </section>
      <section className="flow-card">
        <h2>Tình trạng kho</h2>
        {items.map((item) => (
          <div className="flow-row" key={item.id}>
            <div><h3>{item.name}</h3><small>{item.size} · {formatVND(item.price)}/ngày</small></div>
            <select value={item.status} onChange={(event) => setItems((all) => all.map((entry) => entry.id === item.id ? { ...entry, status: event.target.value } : entry))}>
              <option value="available">Sẵn sàng</option>
              <option value="rented">Đang thuê</option>
              <option value="cleaning">Đang giặt</option>
              <option value="repair">Đang sửa</option>
            </select>
          </div>
        ))}
      </section>
    </main>
  );

  const renderAdmin = () => (
    <main className="container flow-page">
      <div className="flow-heading">
        <span className="flow-kicker">QUẢN TRỊ VIÊN</span>
        <h1>Tổng quan cửa hàng</h1>
      </div>
      <div className="flow-metrics">
        <article><small>Sản phẩm</small><b>{items.length}</b></article>
        <article><small>Đơn thuê</small><b>{orders.length}</b></article>
        <article><small>Doanh thu</small><b>{formatVND(orders.reduce((sum, order) => sum + order.fee, 0))}</b></article>
      </div>
      <section className="flow-card">
        <h2>Danh mục</h2>
        <p>Danh mục sản phẩm đang hiển thị trên trang chủ và danh sách đồ.</p>
        <button className="btn-primary" onClick={() => navigate("/products")}>Quản lý sản phẩm</button>
      </section>
    </main>
  );

  const renderAbout = () => (
    <main className="container flow-page">
      <div className="flow-heading">
        <span className="flow-kicker">VỀ RENTWEAR</span>
        <h1>Thuê đồ cho những dịp đáng nhớ</h1>
        <p>RentWear giúp khách hàng khám phá, đặt thuê và theo dõi trang phục trên cùng một nền tảng.</p>
      </div>
    </main>
  );

  const renderPolicy = () => (
    <main className="container flow-page">
      <div className="flow-heading">
        <span className="flow-kicker">HƯỚNG DẪN</span>
        <h1>Chính sách thuê &amp; đặt cọc</h1>
        <p>Chọn ngày thuê, kiểm tra phí và tiền cọc trong chi tiết sản phẩm. Nhân viên xác nhận nhận/trả đồ tại cửa hàng.</p>
      </div>
    </main>
  );

  return (
    <>
      <IconSprite />
      <Header />
      <Routes>
        <Route path="/" element={<HomePage />} />
        <Route path="/products" element={renderProducts()} />
        <Route path="/product" element={renderProduct()} />
        <Route path="/orders" element={renderOrders()} />
        <Route path="/about" element={renderAbout()} />
        <Route path="/policy" element={renderPolicy()} />

        {/* Chỉ cho khách chưa đăng nhập */}
        <Route element={<GuestOnly />}>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        </Route>

        <Route path="/reset-password" element={<ResetPasswordPage />} />

        {/* Yêu cầu đăng nhập */}
        <Route element={<RequireAuth />}>
          <Route path="/account/profile" element={<ProfilePage />} />
          <Route path="/account/password" element={<ChangePasswordPage />} />

          <Route element={<RequireRole roles={["STAFF", "ADMIN"]} />}>
            <Route path="/staff/*" element={renderStaff()} />
          </Route>

          <Route element={<RequireRole roles={["ADMIN"]} />}>
            <Route path="/admin/*" element={renderAdmin()} />
          </Route>
        </Route>

        <Route path="/403" element={<ForbiddenPage />} />
        <Route path="*" element={<NotFoundPage />} />
      </Routes>
      <Footer />
      {toast && <div className="flow-toast" role="status">{toast}</div>}
    </>
  );
}
