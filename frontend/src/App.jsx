import { Route, Routes, useLocation } from "react-router-dom";
import IconSprite from "./components/IconSprite.jsx";
import Header from "./components/Header.jsx";
import Footer from "./components/Footer.jsx";
import DashboardLayout from "./layouts/DashboardLayout.jsx";
import HomePage from "./pages/HomePage.jsx";
import ProductsPage from "./pages/demo/ProductsPage.jsx";
import ProductDetailPage from "./pages/demo/ProductDetailPage.jsx";
import OrdersPage from "./pages/demo/OrdersPage.jsx";
import AboutPage from "./pages/demo/AboutPage.jsx";
import PolicyPage from "./pages/demo/PolicyPage.jsx";
import StaffHomePage from "./pages/staff/StaffHomePage.jsx";
import AdminHomePage from "./pages/admin/AdminHomePage.jsx";
import NotFoundPage from "./pages/NotFoundPage.jsx";
import LoginPage from "./pages/auth/LoginPage.jsx";
import RegisterPage from "./pages/auth/RegisterPage.jsx";
import ForgotPasswordPage from "./pages/auth/ForgotPasswordPage.jsx";
import ResetPasswordPage from "./pages/auth/ResetPasswordPage.jsx";
import ProfilePage from "./pages/account/ProfilePage.jsx";
import ChangePasswordPage from "./pages/account/ChangePasswordPage.jsx";
import { useAuth } from "./auth/AuthContext.jsx";
import { DemoProvider } from "./demo/DemoContext.jsx";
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

  return (
    <DemoProvider>
      <IconSprite />
      {!hideSiteChrome && <Header />}
      <Routes>
        <Route path="/" element={<HomePage />} />
        <Route path="/products" element={<ProductsPage />} />
        <Route path="/product" element={<ProductDetailPage />} />
        <Route path="/orders" element={<OrdersPage />} />
        <Route path="/about" element={<AboutPage />} />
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

          <Route element={<RequireRole roles={["STAFF", "ADMIN"]} />}>
            <Route path="/staff" element={<DashboardLayout />}>
              <Route index element={<StaffHomePage />} />
              <Route path="*" element={<NotFoundPage />} />
            </Route>
          </Route>

          <Route element={<RequireRole roles={["ADMIN"]} />}>
            <Route path="/admin" element={<DashboardLayout />}>
              <Route index element={<AdminHomePage />} />
              <Route path="*" element={<NotFoundPage />} />
            </Route>
          </Route>
        </Route>

        <Route path="*" element={<NotFoundPage />} />
      </Routes>
      {!hideSiteChrome && <Footer />}
    </DemoProvider>
  );
}
