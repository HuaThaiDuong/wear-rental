import { Navigate, Route, Routes, useLocation } from "react-router-dom";
import IconSprite from "./components/IconSprite.jsx";
import Header from "./components/Header.jsx";
import Footer from "./components/Footer.jsx";
import CustomerLayout from "./layouts/CustomerLayout.jsx";
import DashboardLayout from "./layouts/DashboardLayout.jsx";
import HomePage from "./pages/HomePage.jsx";
import StaffHomePage from "./pages/staff/StaffHomePage.jsx";
import AdminHomePage from "./pages/admin/AdminHomePage.jsx";
import AdminCatalogPage from "./pages/admin/AdminCatalogPage.jsx";
import SizeChartPage from "./pages/admin/SizeChartPage.jsx";
import AuditLogPage from "./pages/admin/AuditLogPage.jsx";
import AccountListPage from "./pages/admin/AccountListPage.jsx";
import AccountDetailPage from "./pages/admin/AccountDetailPage.jsx";
import SettingsPage from "./pages/admin/SettingsPage.jsx";
import PaymentListPage from "./pages/admin/PaymentListPage.jsx";
import AdminVouchersPage from "./pages/admin/AdminVouchersPage.jsx";
import CustomerListPage from "./pages/staff/CustomerListPage.jsx";
import CustomerDetailPage from "./pages/staff/CustomerDetailPage.jsx";
import StaffProductListPage from "./pages/staff/StaffProductListPage.jsx";
import StaffProductFormPage from "./pages/staff/StaffProductFormPage.jsx";
import StaffProductMediaPage from "./pages/staff/StaffProductMediaPage.jsx";
import StaffOrderDetailPage from "./pages/staff/StaffOrderDetailPage.jsx";
import StaffOrderListPage from "./pages/staff/StaffOrderListPage.jsx";
import StaffInventoryPage from "./pages/staff/StaffInventoryPage.jsx";
import WalkInOrderPage from "./pages/staff/WalkInOrderPage.jsx";
import MaintenancePage from "./pages/staff/MaintenancePage.jsx";
import TimelinePage from "./pages/staff/TimelinePage.jsx";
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
import MyRentalsPage from "./pages/account/MyRentalsPage.jsx";
import WishlistPage from "./pages/account/WishlistPage.jsx";
import AdminReviewsPage from "./pages/admin/AdminReviewsPage.jsx";
import MyRentalDetailPage from "./pages/account/MyRentalDetailPage.jsx";
import MyFittingsPage from "./pages/account/MyFittingsPage.jsx";
import MessagesPage from "./pages/account/MessagesPage.jsx";
import FittingPage from "./pages/fitting/FittingPage.jsx";
import StaffFittingsPage from "./pages/staff/StaffFittingsPage.jsx";
import StaffMessagesPage from "./pages/staff/StaffMessagesPage.jsx";
import PaymentPage from "./pages/payment/PaymentPage.jsx";
import PaymentResultPage from "./pages/payment/PaymentResultPage.jsx";
import CartPage from "./pages/cart/CartPage.jsx";
import CheckoutPage from "./pages/cart/CheckoutPage.jsx";
import { useAuth } from "./auth/AuthContext.jsx";
import RequireAuth from "./auth/RequireAuth.jsx";
import RequireRole from "./auth/RequireRole.jsx";
import GuestOnly from "./auth/GuestOnly.jsx";
import "./styles/flows.css";

export default function App() {
  const { pathname } = useLocation();
  const { user } = useAuth();

  // Chỉ ẩn Header/Footer site khi user THỰC SỰ được vào khu dashboard đó
  const inStaff = /^\/staff(\/|$)/.test(pathname);
  const inAdmin = /^\/admin(\/|$)/.test(pathname);
  const hideSiteChrome =
    (inAdmin && user?.role === "ADMIN") ||
    (inStaff && (user?.role === "STAFF" || user?.role === "ADMIN"));

  // Mật khẩu tạm do admin cấp: phải đổi trước khi vào bất kỳ trang nào khác (vẫn đăng xuất được từ trang đó)
  if (user?.mustChangePassword && pathname !== "/account/password") {
    return <Navigate to="/account/password" replace />;
  }

  return (
    <>
      <IconSprite />
      {!hideSiteChrome && <Header />}
      <Routes>
        {/* Trang khách: có thanh icon */}
        <Route element={<CustomerLayout />}>
          <Route path="/" element={<HomePage />} />
          <Route path="/products" element={<ProductListPage />} />
          <Route path="/products/:slug" element={<ProductDetailPage />} />
          <Route path="/orders" element={<Navigate to="/account/rentals" replace />} />
          <Route path="/about" element={<AboutPage />} />
          <Route path="/faq" element={<FaqPage />} />
          <Route path="/policy" element={<PolicyPage />} />

          <Route element={<RequireAuth />}>
            <Route path="/account/profile" element={<ProfilePage />} />
            <Route path="/account/password" element={<ChangePasswordPage />} />
            <Route element={<RequireRole roles={["CUSTOMER"]} />}>
              <Route path="/account/rentals" element={<MyRentalsPage />} />
              <Route path="/account/wishlist" element={<WishlistPage />} />
              <Route path="/account/fittings" element={<MyFittingsPage />} />
              <Route path="/account/messages" element={<MessagesPage />} />
              <Route path="/fitting" element={<FittingPage />} />
              <Route path="/cart" element={<CartPage />} />
              <Route path="/checkout" element={<CheckoutPage />} />
              <Route path="/account/rentals/:id" element={<MyRentalDetailPage />} />
              <Route path="/payment/:orderId" element={<PaymentPage />} />
              <Route path="/payment/:orderId/result" element={<PaymentResultPage />} />
            </Route>
          </Route>

          <Route path="*" element={<NotFoundPage />} />
        </Route>

        {/* Chỉ cho khách chưa đăng nhập */}
        <Route element={<GuestOnly />}>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        </Route>

        <Route path="/reset-password" element={<ResetPasswordPage />} />

        {/* Khu nhân viên, quản trị: bố cục riêng */}
        <Route element={<RequireAuth />}>
          <Route element={<RequireRole roles={["STAFF", "ADMIN"]} />}>
            <Route path="/staff" element={<DashboardLayout />}>
              <Route index element={<StaffHomePage />} />
              <Route path="products" element={<StaffProductListPage />} />
              <Route path="products/new" element={<StaffProductFormPage />} />
              <Route path="products/:id/edit" element={<StaffProductFormPage />} />
              <Route path="products/:id/media" element={<StaffProductMediaPage />} />
              <Route path="inventory" element={<StaffInventoryPage />} />
              <Route path="orders" element={<StaffOrderListPage />} />
              <Route path="fittings" element={<StaffFittingsPage />} />
              <Route path="messages" element={<StaffMessagesPage />} />
              <Route path="orders/:id" element={<StaffOrderDetailPage />} />
              <Route path="walk-in" element={<WalkInOrderPage />} />
              <Route path="timeline" element={<TimelinePage />} />
              <Route path="maintenance" element={<MaintenancePage />} />
              <Route path="customers" element={<CustomerListPage />} />
              <Route path="customers/:id" element={<CustomerDetailPage />} />
              <Route path="*" element={<NotFoundPage />} />
            </Route>
          </Route>

          <Route element={<RequireRole roles={["ADMIN"]} />}>
            <Route path="/admin" element={<DashboardLayout />}>
              <Route index element={<AdminHomePage />} />
              <Route path="accounts" element={<AccountListPage />} />
              <Route path="accounts/:id" element={<AccountDetailPage />} />
              <Route path="payments" element={<PaymentListPage />} />
              <Route path="settings" element={<SettingsPage />} />
              <Route path="catalog" element={<AdminCatalogPage />} />
              <Route path="size-charts" element={<SizeChartPage />} />
              <Route path="reviews" element={<AdminReviewsPage />} />
              <Route path="audit-logs" element={<AuditLogPage />} />
              <Route path="vouchers" element={<AdminVouchersPage />} />
              <Route path="*" element={<NotFoundPage />} />
            </Route>
          </Route>
        </Route>
      </Routes>
      {!hideSiteChrome && <Footer />}
    </>
  );
}
