import { useEffect, useRef } from "react";
import { useLocation } from "react-router-dom";
import { useAuth } from "../auth/AuthContext.jsx";
import { useChatWidget } from "../chat/ChatWidgetContext.jsx";
import useChatThread from "../chat/useChatThread.js";
import ChatThread from "./chat/ChatThread.jsx";
import Icon from "./Icon.jsx";
import "../styles/chat-widget.css";

// Trang thanh toán có nút riêng ở đáy, trang tin nhắn đã là khung chat
const HIDDEN_ON = /^\/(checkout|payment|account\/messages)(\/|$)/;

// Nút nổi của khách. Chỉ hỏi tin khi khung đang mở (Panel mới gọi useChatThread)
export default function ChatWidget() {
  const { user } = useAuth();
  const { pathname } = useLocation();
  const { open, openChat } = useChatWidget();

  if (user?.role !== "CUSTOMER" || HIDDEN_ON.test(pathname)) return null;

  return (
    <div className="chat-widget">
      {open ? (
        <Panel />
      ) : (
        <button type="button" className="chat-widget__launcher" onClick={() => openChat()}>
          <Icon name="i-message" size={21} />
          <span>Chat với cửa hàng</span>
        </button>
      )}
    </div>
  );
}

function Panel() {
  const { product, clearProduct, closeChat, refreshUnread } = useChatWidget();
  const thread = useChatThread("/me/chat", { onRead: refreshUnread });
  const panelRef = useRef(null);

  useEffect(() => {
    panelRef.current.focus();
    const handleKeyDown = (event) => {
      if (event.key === "Escape") closeChat();
    };
    document.addEventListener("keydown", handleKeyDown);
    return () => document.removeEventListener("keydown", handleKeyDown);
  }, [closeChat]);

  // Ở điện thoại khung chat phủ kín trang, không đóng thì khách không thấy sản phẩm vừa bấm
  const onOpenProduct = () => {
    if (window.matchMedia("(max-width: 760px)").matches) closeChat();
  };

  return (
    <section className="chat-widget__panel" aria-label="Chat với cửa hàng" ref={panelRef} tabIndex={-1}>
      <header className="chat-widget__header">
        <span className="chat-widget__avatar">RW</span>
        <span className="chat-widget__title">
          <strong>Chat với RentWear</strong>
          <small>Tư vấn sản phẩm và đơn thuê</small>
        </span>
        <button type="button" className="chat-widget__close" onClick={closeChat} aria-label="Đóng chat">
          ×
        </button>
      </header>
      <div className="messages-page--widget">
        <div className="messages-panel messages-panel--customer">
          <ChatThread thread={thread} product={product} onClearProduct={clearProduct} onOpenProduct={onOpenProduct} />
        </div>
      </div>
    </section>
  );
}
