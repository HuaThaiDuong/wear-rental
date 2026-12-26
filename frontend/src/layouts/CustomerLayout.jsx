import { useCallback, useEffect, useState } from "react";
import { NavLink, Outlet, useLocation, useMatch, useNavigate, useNavigationType, useSearchParams } from "react-router-dom";
import { useAuth } from "../auth/AuthContext.jsx";
import { useCart } from "../cart/CartContext.jsx";
import { ChatWidgetContext } from "../chat/ChatWidgetContext.jsx";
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
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const navigationType = useNavigationType();
  const paying = useMatch("/payment/:orderId"); // trang này có nút dính đáy riêng
  const isMessagesPage = pathname === "/account/messages";
  const [chatOpen, setChatOpen] = useState(false);
  const [chatProductId, setChatProductId] = useState(null);
  const [chatRequestId, setChatRequestId] = useState(0);

  const openChat = useCallback((productId = null) => {
    setChatProductId(productId);
    setChatOpen(true);
    setChatRequestId((current) => current + 1);
  }, []);

  const closeChat = useCallback(() => setChatOpen(false), []);

  // Bấm link ở thanh icon/footer thì trang mới mở từ đầu; nút Back giữ vị trí cuộn cũ
  useEffect(() => {
    if (navigationType !== "POP") window.scrollTo(0, 0);
  }, [pathname]);

  useEffect(() => {
    if (user?.role !== "CUSTOMER") return;
    const legacyProductId = Number(searchParams.get("productId")) || null;
    const queryProductId = Number(searchParams.get("openChatProduct")) || legacyProductId;
    const hasProductRequest = searchParams.has("openChatProduct")
      || (pathname === "/account/messages" && searchParams.has("productId"));
    if (!hasProductRequest) return;
    openChat(queryProductId);
    navigate("/", { replace: true });
  }, [user?.role, pathname, searchParams, openChat, navigate]);

  const isStaff = user?.role === "STAFF" || user?.role === "ADMIN";

  return (
    <ChatWidgetContext.Provider value={{
      open: chatOpen,
      productId: chatProductId,
      requestId: chatRequestId,
      openChat,
      closeChat,
    }}>
      <div className={paying ? "shell" : "shell shell--bar"}>
        <nav className="side-nav" aria-label="Điều hướng chính">
          <div className="side-nav__list">
            {ITEMS.filter((item) => !(item.customer && isStaff)).map(({ to, label, icon, end }) => (
              <NavLink key={to} to={to} end={end} className="side-nav__item">
                <span className="side-nav__icon">
                  <Icon name={icon} size={20} />
                  {to === "/cart" && count > 0 && <span className="side-nav__count">{count}</span>}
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
      {!isMessagesPage && <ChatWidget />}
    </ChatWidgetContext.Provider>
  );
}
