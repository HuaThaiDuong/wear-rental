import { useEffect } from "react";
import { useAuth } from "../auth/AuthContext.jsx";
import { useChatWidget } from "../chat/ChatWidgetContext.jsx";
import Icon from "./Icon.jsx";
import MessagesPage from "../pages/account/MessagesPage.jsx";
import "../styles/chat-widget.css";

export default function ChatWidget() {
  const { user } = useAuth();
  const { open, productId, requestId, openChat, closeChat } = useChatWidget();

  useEffect(() => {
    if (!open) return undefined;
    const handleKeyDown = (event) => {
      if (event.key === "Escape") closeChat();
    };
    document.addEventListener("keydown", handleKeyDown);
    return () => document.removeEventListener("keydown", handleKeyDown);
  }, [open, closeChat]);

  if (user?.role !== "CUSTOMER") return null;

  return (
    <div className="chat-widget">
      {open ? (
        <section className="chat-widget__panel" aria-label="Chat với cửa hàng">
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
          <MessagesPage
            key={requestId}
            floating
            productId={productId}
          />
        </section>
      ) : (
        <button type="button" className="chat-widget__launcher" onClick={() => openChat(null)}>
          <Icon name="i-message" size={21} />
          <span>Chat với cửa hàng</span>
        </button>
      )}
    </div>
  );
}
