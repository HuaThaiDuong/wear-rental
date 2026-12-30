import { useChatWidget } from "../../chat/ChatWidgetContext.jsx";
import { chatTime } from "../../chat/format.js";
import useChatThread from "../../chat/useChatThread.js";
import ChatThread from "../../components/chat/ChatThread.jsx";
import "../../styles/messages.css";

// Tin nhắn của khách: mỗi khách chỉ có một hội thoại với cửa hàng
export default function MessagesPage() {
  const { refreshUnread } = useChatWidget();
  const thread = useChatThread("/me/chat", { onRead: refreshUnread });
  const last = thread.data?.messages.at(-1);

  return (
    <main className="container messages-page">
      <header className="messages-heading">
        <div>
          <span className="messages-kicker">HỖ TRỢ TỪ CỬA HÀNG</span>
          <h1>Tin nhắn với cửa hàng</h1>
          <p>Trao đổi trực tiếp với RentWear về sản phẩm, lịch thuê và đơn hàng.</p>
        </div>
      </header>

      <section className="messages-panel messages-panel--customer has-conversation">
        <aside className="messages-inbox" aria-label="Cuộc trò chuyện với cửa hàng">
          <div className="messages-inbox__top">
            <h2>Hộp thư</h2>
          </div>
          <div className="messages-store-card">
            <span className="messages-store-card__logo">RW</span>
            <span>
              <strong>RentWear</strong>
              <small>Tư vấn thuê & hỗ trợ đơn hàng</small>
            </span>
          </div>
          {last && (
            <div className="message-preview is-active">
              <span className="message-avatar">RW</span>
              <span className="message-preview__body">
                <span className="message-preview__top">
                  <strong>RentWear</strong>
                  <time dateTime={last.createdAt}>{chatTime(last.createdAt, true)}</time>
                </span>
                <span className="message-preview__bottom">
                  <span>{!last.fromStore && "Bạn: "}{last.content}</span>
                </span>
              </span>
            </div>
          )}
        </aside>
        <ChatThread thread={thread} />
      </section>
    </main>
  );
}
