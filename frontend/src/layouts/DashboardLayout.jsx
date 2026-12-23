import { Link, NavLink, Outlet, useLocation } from "react-router-dom";
import { useAuth } from "../auth/AuthContext.jsx";
import "../styles/dashboard.css";

// Chép path SVG từ bản thiết kế
const ICONS = {
  chart: <path d="M4 20V10M10 20V4M16 20v-7M22 20H2" />,
  list: <path d="M8 6h12M8 12h12M8 18h12M4 6h.01M4 12h.01M4 18h.01" />,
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

  // Cấu hình nhóm menu theo vai trò. end: chỉ sáng khi đúng đường dẫn (không sáng ở trang con)
  const groups = isAdmin
    ? [
        {
          title: "Quản trị",
          items: [
            { to: "/admin", label: "Tổng quan", icon: "chart", end: true },
            { to: "/admin/catalog", label: "Danh mục & dịp", icon: "list" },
          ],
        },
        {
          title: "Vận hành",
          items: [
            { to: "/staff", label: "Khu nhân viên", icon: "list", end: true },
            { to: "/staff/orders", label: "Đơn thuê", icon: "list" },
            { to: "/staff/walk-in", label: "Tạo đơn tại quầy", icon: "list" },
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
            { to: "/staff/walk-in", label: "Tạo đơn tại quầy", icon: "list" },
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
  } else if (pathname === "/admin/catalog") {
    crumbGroup = "Quản trị";
    crumbTitle = "Danh mục & dịp";
  } else if (pathname.startsWith("/staff/")) {
    crumbGroup = "Vận hành";
    if (pathname === "/staff/products") crumbTitle = "Sản phẩm";
    else if (pathname === "/staff/inventory") crumbTitle = "Kho đồ";
    else if (pathname === "/staff/orders") crumbTitle = "Đơn thuê";
    else if (pathname === "/staff/walk-in") crumbTitle = "Tạo đơn tại quầy";
    else if (pathname === "/staff/timeline") crumbTitle = "Lịch tồn kho";
    else if (pathname === "/staff/maintenance") crumbTitle = "Bảo trì";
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
            <Link className="env" to="/">
              <span>Xem trang web</span>
              <DashIcon name="ext" small />
            </Link>
          </header>

          <div className="page">
            <Outlet />
          </div>
        </div>
      </div>
    </div>
  );
}
