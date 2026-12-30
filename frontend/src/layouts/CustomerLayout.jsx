import { useCallback, useEffect, useState } from "react";
import { NavLink, Outlet, useLocation, useMatch, useNavigationType } from "react-router-dom";
import { useAuth } from "../auth/AuthContext.jsx";
import { useCart } from "../cart/CartContext.jsx";
import { ChatWidgetContext } from "../chat/ChatWidgetContext.jsx";
import useUnreadCount from "../chat/useUnreadCount.js";
import ChatWidget from "../components/ChatWidget.jsx";
import Icon from "../components/Icon.jsx";
import "../styles/customer-layout.css";

// end: chỉ sáng khi đúng đường dẫn. customer: ẩn với STAFF/ADMIN
const ITEMS = [
  { to: "/", label: "Trang chủ", icon: "i-home", end: true },
  { to: "/products", label: "Trang phục", icon: "i-hanger" },
  { to: "/cart", label: "Giỏ thuê", icon: "i-cart", customer: true },
  { to: "/account/rentals", label: "Đơn thuê", icon: "i-receipt", customer: true },
  { to: "/account/messages", label: "Tin nhắn", icon: "i-message", customer: true },
  { to: "/policy", label: "Chính sách", icon: "i-shield" },
];

// Khung các trang khách: cột icon bên trái, dưới 1024px thành thanh icon dính đáy (cùng một <nav>, đổi bằng CSS)
export default function CustomerLayout() {
  const { user } = useAuth();
  const { count } = useCart();
  const { pathname } = useLocation();
  const navigationType = useNavigationType();
  const paying = useMatch("/payment/:orderId"); // trang này có nút dính đáy riêng
  const [chat, setChat] = useState({ open: false, product: null });
  const [unread, refreshUnread] = useUnreadCount(user?.role === "CUSTOMER" ? "/me/chat" : null);

  const openChat = useCallback((product = null) => setChat({ open: true, product }), []);
  const closeChat = useCallback(() => setChat((c) => ({ ...c, open: false })), []);
  const clearProduct = useCallback(() => setChat((c) => ({ ...c, product: null })), []);

  // Bấm link ở thanh icon/footer thì trang mới mở từ đầu; nút Back giữ vị trí cuộn cũ
  useEffect(() => {
    if (navigationType !== "POP") window.scrollTo(0, 0);
  }, [pathname]);

  const isStaff = user?.role === "STAFF" || user?.role === "ADMIN";
  const counts = { "/cart": count, "/account/messages": unread };

  return (
    <ChatWidgetContext.Provider value={{ ...chat, openChat, closeChat, clearProduct, refreshUnread }}>
      <div className={paying ? "shell" : "shell shell--bar"}>
        <nav className="side-nav" aria-label="Điều hướng chính">
          <div className="side-nav__list">
            {ITEMS.filter((item) => !(item.customer && isStaff)).map(({ to, label, icon, end }) => (
              <NavLink key={to} to={to} end={end} className="side-nav__item">
                <span className="side-nav__icon">
                  <Icon name={icon} size={20} />
                  {counts[to] > 0 && <span className="side-nav__count">{counts[to]}</span>}
                </span>
                {label}
              </NavLink>
            ))}
          </div>
        </nav>
        <div className="shell__content">
          <Outlet />
        </div>
      </div>
      <ChatWidget />
    </ChatWidgetContext.Provider>
  );
}
