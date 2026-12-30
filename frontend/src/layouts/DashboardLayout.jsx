import { Link, NavLink, Outlet, useLocation } from "react-router-dom";
import { useAuth } from "../auth/AuthContext.jsx";
import useUnreadCount from "../chat/useUnreadCount.js";
import NotificationBell from "../components/NotificationBell.jsx";
import "../styles/dashboard.css";
import "../styles/messages.css";

// Chép path SVG từ bản thiết kế
const ICONS = {
  chart: <path d="M4 20V10M10 20V4M16 20v-7M22 20H2" />,
  list: <path d="M8 6h12M8 12h12M8 18h12M4 6h.01M4 12h.01M4 18h.01" />,
  message: <path d="M20 11.5a7.5 7.5 0 0 1-7.5 7.5H5l-2 2v-6a7.5 7.5 0 1 1 17-3.5ZM8 11h.01M12 11h.01M16 11h.01" />,
  users: (
    <>
      <path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2" />
      <circle cx="9" cy="7" r="4" />
      <path d="M22 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75" />
    </>
  ),
  settings: (
    <>
      <circle cx="12" cy="12" r="3" />
      <path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09a1.65 1.65 0 0 0-1-1.51 1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09a1.65 1.65 0 0 0 1.51-1 1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9c.26.6.77 1 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1Z" />
    </>
  ),
  wallet: (
    <>
      <rect x="2" y="5" width="20" height="14" rx="2" />
      <path d="M2 10h20" />
    </>
  ),
  out: <path d="M15 4h4v16h-4M10 8l-4 4 4 4M6 12h10" />,
  ext: <path d="M14 4h6v6M20 4l-9 9M18 14v6H4V6h6" />,
};

function DashIcon({ name, small = false }) {
  return (
    <svg
      className={small ? "i s" : "i"}
      viewBox="0 0 24 24"
      aria-hidden="true"
    >
      {ICONS[name]}
    </svg>
  );
}

export default function DashboardLayout() {
  const { user, logout } = useAuth();
  const { pathname } = useLocation();
  const isAdmin = user?.role === "ADMIN";
  const [unreadChats, refreshUnread] = useUnreadCount("/staff/chats");

  // Cấu hình nhóm menu theo vai trò. end: chỉ sáng khi đúng đường dẫn (không sáng ở trang con)
  const groups = isAdmin
    ? [
        {
          title: "Quản trị",
          items: [
            { to: "/admin", label: "Tổng quan", icon: "chart", end: true },
            { to: "/admin/accounts", label: "Tài khoản", icon: "users" },
            { to: "/admin/payments", label: "Thanh toán", icon: "wallet" },
            { to: "/admin/settings", label: "Cài đặt", icon: "settings" },
            { to: "/admin/catalog", label: "Danh mục & dịp", icon: "list" },
            { to: "/admin/size-charts", label: "Bảng size", icon: "list" },
            { to: "/admin/reviews", label: "Đánh giá", icon: "list" },
            { to: "/admin/audit-logs", label: "Nhật ký", icon: "list" },
            { to: "/admin/vouchers", label: "Mã giảm giá", icon: "list" },
          ],
        },
        {
          title: "Vận hành",
          items: [
            { to: "/staff", label: "Khu nhân viên", icon: "list", end: true },
            { to: "/staff/orders", label: "Đơn thuê", icon: "list" },
            { to: "/staff/messages", label: "Tin nhắn", icon: "message", count: unreadChats },
            { to: "/staff/fittings", label: "Lịch thử đồ", icon: "list" },
            { to: "/staff/walk-in", label: "Tạo đơn tại quầy", icon: "list" },
            { to: "/staff/customers", label: "Khách hàng", icon: "users" },
            { to: "/staff/inventory", label: "Kho đồ", icon: "list" },
            { to: "/staff/timeline", label: "Lịch tồn kho", icon: "list" },
            { to: "/staff/maintenance", label: "Bảo trì", icon: "list" },
            { to: "/staff/products", label: "Sản phẩm", icon: "list" },
          ],
        },
      ]
    : [
        {
          title: "Vận hành",
          items: [
            { to: "/staff", label: "Tổng quan", icon: "chart", end: true },
            { to: "/staff/orders", label: "Đơn thuê", icon: "list" },
            { to: "/staff/messages", label: "Tin nhắn", icon: "message", count: unreadChats },
            { to: "/staff/fittings", label: "Lịch thử đồ", icon: "list" },
            { to: "/staff/walk-in", label: "Tạo đơn tại quầy", icon: "list" },
            { to: "/staff/customers", label: "Khách hàng", icon: "users" },
            { to: "/staff/inventory", label: "Kho đồ", icon: "list" },
            { to: "/staff/timeline", label: "Lịch tồn kho", icon: "list" },
            { to: "/staff/maintenance", label: "Bảo trì", icon: "list" },
            { to: "/staff/products", label: "Sản phẩm", icon: "list" },
          ],
        },
      ];

  // Xác định breadcrumb trên topbar theo route hiện tại
  let crumbGroup = isAdmin ? "Quản trị" : "Vận hành";
  let crumbTitle = "Không tìm thấy trang";
  if (pathname === "/admin") {
    crumbGroup = "Quản trị";
    crumbTitle = "Tổng quan";
  } else if (pathname === "/staff") {
    crumbGroup = "Vận hành";
    crumbTitle = isAdmin ? "Khu nhân viên" : "Tổng quan";
  } else if (pathname === "/admin/accounts") {
    crumbGroup = "Quản trị";
    crumbTitle = "Tài khoản";
  } else if (/^\/admin\/accounts\/[^/]+$/.test(pathname)) {
    crumbGroup = "Quản trị";
    crumbTitle = "Chi tiết tài khoản";
  } else if (pathname === "/admin/payments") {
    crumbGroup = "Quản trị";
    crumbTitle = "Thanh toán";
  } else if (pathname === "/admin/settings") {
    crumbGroup = "Quản trị";
    crumbTitle = "Cài đặt";
  } else if (pathname === "/admin/catalog") {
    crumbGroup = "Quản trị";
    crumbTitle = "Danh mục & dịp";
  } else if (pathname === "/admin/reviews") {
    crumbGroup = "Quản trị";
    crumbTitle = "Đánh giá";
  } else if (pathname === "/admin/size-charts") {
    crumbGroup = "Quản trị";
    crumbTitle = "Bảng size";
  } else if (pathname === "/admin/audit-logs") {
    crumbGroup = "Quản trị";
    crumbTitle = "Nhật ký";
  } else if (pathname === "/admin/vouchers") {
    crumbGroup = "Quản trị";
    crumbTitle = "Mã giảm giá";
  } else if (pathname.startsWith("/staff/")) {
    crumbGroup = "Vận hành";
    if (pathname === "/staff/products") crumbTitle = "Sản phẩm";
    else if (pathname === "/staff/inventory") crumbTitle = "Kho đồ";
    else if (pathname === "/staff/orders") crumbTitle = "Đơn thuê";
    else if (pathname === "/staff/messages") crumbTitle = "Tin nhắn";
    else if (pathname === "/staff/fittings") crumbTitle = "Lịch thử đồ";
    else if (pathname === "/staff/walk-in") crumbTitle = "Tạo đơn tại quầy";
    else if (pathname === "/staff/timeline") crumbTitle = "Lịch tồn kho";
    else if (pathname === "/staff/maintenance") crumbTitle = "Bảo trì";
    else if (pathname === "/staff/customers") crumbTitle = "Khách hàng";
    else if (/^\/staff\/customers\/[^/]+$/.test(pathname)) crumbTitle = "Chi tiết khách hàng";
    else if (pathname === "/staff/products/new") crumbTitle = "Thêm sản phẩm";
    else if (/^\/staff\/products\/[^/]+\/edit$/.test(pathname)) crumbTitle = "Sửa sản phẩm";
    else if (/^\/staff\/products\/[^/]+\/media$/.test(pathname)) crumbTitle = "Ảnh & video";
    else if (/^\/staff\/orders\/[^/]+$/.test(pathname)) crumbTitle = "Chi tiết đơn";
  }

  const initial = (user?.fullName?.trim()?.[0] || "U").toUpperCase();

  return (
    <div className="dash">
      <div className="app dense">
        <aside className="side">
          <div className="logo">
            <div className="w">
              <i>rent</i>
              <b>wear</b>
            </div>
            <small>{isAdmin ? "Trang quản trị" : "Khu nhân viên"}</small>
          </div>

          {groups.map((group) => (
            <div className="ngrp" key={group.title}>
              <h6>{group.title}</h6>
              {group.items.map((item) => (
                <NavLink
                  key={item.to}
                  to={item.to}
                  end={item.end}
                  data-tip={item.label}
                  className={({ isActive }) => (isActive ? "nav on" : "nav")}
                >
                  <DashIcon name={item.icon} />
                  <span className="t">{item.label}</span>
                  {item.count > 0 && <span className="nav-count">{item.count}</span>}
                </NavLink>
              ))}
            </div>
          ))}

          <div className="me">
            <span className="avatar" aria-hidden="true">{initial}</span>
            <div>
              <div>{user?.fullName}</div>
              <small>{isAdmin ? "Quản trị viên" : "Nhân viên"}</small>
            </div>
            <button
              type="button"
              aria-label="Đăng xuất"
              title="Đăng xuất"
              onClick={logout}
            >
              <DashIcon name="out" small />
            </button>
          </div>
        </aside>

        <div className="main">
          <header className="top">
            <span className="tcrumb">
              {crumbGroup} › <b>{crumbTitle}</b>
            </span>
            <NotificationBell />
            <Link className="env" to="/">
              <span>Xem trang web</span>
              <DashIcon name="ext" small />
            </Link>
          </header>

          <div className="page">
            <Outlet context={{ refreshUnread }} />
          </div>
        </div>
      </div>
    </div>
  );
}
