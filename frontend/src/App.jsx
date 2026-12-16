import { useState } from "react";
import { Route, Routes, useLocation, useNavigate } from "react-router-dom";
import IconSprite from "./components/IconSprite.jsx";
import Header from "./components/Header.jsx";
import Footer from "./components/Footer.jsx";
import DashboardLayout from "./layouts/DashboardLayout.jsx";
import HomePage from "./pages/HomePage.jsx";
import StaffHomePage from "./pages/staff/StaffHomePage.jsx";
import AdminHomePage from "./pages/admin/AdminHomePage.jsx";
import AdminCatalogPage from "./pages/admin/AdminCatalogPage.jsx";
import StaffProductListPage from "./pages/staff/StaffProductListPage.jsx";
import StaffProductFormPage from "./pages/staff/StaffProductFormPage.jsx";
import StaffProductMediaPage from "./pages/staff/StaffProductMediaPage.jsx";
import ProductListPage from "./pages/products/ProductListPage.jsx";
import ProductDetailPage from "./pages/products/ProductDetailPage.jsx";
import AboutPage from "./pages/info/AboutPage.jsx";
import FaqPage from "./pages/info/FaqPage.jsx";
import PolicyPage from "./pages/info/PolicyPage.jsx";
import NotFoundPage from "./pages/NotFoundPage.jsx";
import LoginPage from "./pages/auth/LoginPage.jsx";
import RegisterPage from "./pages/auth/RegisterPage.jsx";
import ForgotPasswordPage from "./pages/auth/ForgotPasswordPage.jsx";
import ResetPasswordPage from "./pages/auth/ResetPasswordPage.jsx";
import ProfilePage from "./pages/account/ProfilePage.jsx";
import ChangePasswordPage from "./pages/account/ChangePasswordPage.jsx";
import MyRentalDetailPage from "./pages/account/MyRentalDetailPage.jsx";
import { useAuth } from "./auth/AuthContext.jsx";
import RequireAuth from "./auth/RequireAuth.jsx";
import RequireRole from "./auth/RequireRole.jsx";
import GuestOnly from "./auth/GuestOnly.jsx";
import { POPULAR_PRODUCTS } from "./data/products.js";
import { formatVND } from "./utils/format.js";
import "./styles/flows.css";

// Dữ liệu demo cho Tổng quan staff/admin và /orders (Iter2/3 thay bằng API)
const initialStock = POPULAR_PRODUCTS.map((product) => ({ ...product, status: "available" }));

export default function App() {
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const { user } = useAuth();
  const [items, setItems] = useState(initialStock);
  const [orders, setOrders] = useState([]);

  // Chỉ ẩn Header/Footer site khi user THỰC SỰ được vào khu dashboard đó
  const inStaff = /^\/staff(\/|$)/.test(pathname);
  const inAdmin = /^\/admin(\/|$)/.test(pathname);
  const hideSiteChrome =
    (inAdmin && user?.role === "ADMIN") ||
    (inStaff && (user?.role === "STAFF" || user?.role === "ADMIN"));

  const setOrderStatus = (id, status) => setOrders((all) => all.map((order) => order.id === id ? { ...order, status } : order));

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

  return (
    <>
      <IconSprite />
      {!hideSiteChrome && <Header />}
      <Routes>
        <Route path="/" element={<HomePage />} />
        <Route path="/products" element={<ProductListPage />} />
        <Route path="/products/:slug" element={<ProductDetailPage />} />
        <Route path="/orders" element={renderOrders()} />
        <Route path="/about" element={<AboutPage />} />
        <Route path="/faq" element={<FaqPage />} />
        <Route path="/policy" element={<PolicyPage />} />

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
          <Route element={<RequireRole roles={["CUSTOMER"]} />}>
            <Route path="/account/rentals/:id" element={<MyRentalDetailPage />} />
          </Route>

          <Route element={<RequireRole roles={["STAFF", "ADMIN"]} />}>
            <Route path="/staff" element={<DashboardLayout />}>
              <Route
                index
                element={
                  <StaffHomePage
                    orders={orders}
                    items={items}
                    setOrderStatus={setOrderStatus}
                    setItems={setItems}
                  />
                }
              />
              <Route path="products" element={<StaffProductListPage />} />
              <Route path="products/new" element={<StaffProductFormPage />} />
              <Route path="products/:id/edit" element={<StaffProductFormPage />} />
              <Route path="products/:id/media" element={<StaffProductMediaPage />} />
              <Route path="*" element={<NotFoundPage />} />
            </Route>
          </Route>

          <Route element={<RequireRole roles={["ADMIN"]} />}>
            <Route path="/admin" element={<DashboardLayout />}>
              <Route index element={<AdminHomePage orders={orders} items={items} />} />
              <Route path="catalog" element={<AdminCatalogPage />} />
              <Route path="*" element={<NotFoundPage />} />
            </Route>
          </Route>
        </Route>

        <Route path="*" element={<NotFoundPage />} />
      </Routes>
      {!hideSiteChrome && <Footer />}
    </>
  );
}
