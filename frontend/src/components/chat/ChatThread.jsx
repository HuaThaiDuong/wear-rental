import { useLayoutEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { chatTime, initials } from "../../chat/format.js";
import { formatVND } from "../../utils/format.js";
import Icon from "../Icon.jsx";
import "../../styles/messages.css";

const NEAR_BOTTOM = 48;

// Danh sách tin + ô nhập, dùng chung cho khách và nhân viên. thread: kết quả của useChatThread.
// product: { id, name, thumbnailUrl, pricePerDay } nằm sẵn trên ô nhập, chỉ gửi đi cùng tin khi bấm gửi.
export default function ChatThread({ thread, asStore = false, product = null, onClearProduct, onOpenProduct, onSent, onBack }) {
  const { data, error, retry, loadingOlder, loadOlder, send } = thread;
  const [draft, setDraft] = useState("");
  const [sending, setSending] = useState(false);
  const [sendError, setSendError] = useState("");
  const [hasNew, setHasNew] = useState(false);
  const listRef = useRef(null);
  const atBottom = useRef(true);
  const busy = useRef(false); // chặn gửi đúp, state sending chỉ để vẽ
  const shown = useRef({}); // { first, last, height } của lần vẽ trước

  const messages = data?.messages ?? [];

  // Chạy sau mọi lần vẽ để height luôn là chiều cao ngay trước lần vẽ kế tiếp
  useLayoutEffect(() => {
    const node = listRef.current;
    if (!node) return;
    const before = shown.current;
    const first = messages[0]?.id;
    const last = messages.at(-1)?.id;
    if (atBottom.current) node.scrollTop = node.scrollHeight;
    else if (first < before.first) node.scrollTop += node.scrollHeight - before.height; // vừa thêm tin cũ lên đầu
    else if (last > before.last) setHasNew(true);
    shown.current = { first, last, height: node.scrollHeight };
  });

  const toBottom = () => {
    atBottom.current = true;
    setHasNew(false);
  };

  const submit = async (event) => {
    event.preventDefault();
    const content = draft.trim();
    if (!content || busy.current) return;
    busy.current = true;
    setSending(true);
    setSendError("");
    try {
      await send(content, product?.id);
      toBottom();
      setDraft("");
      onClearProduct?.();
      onSent?.();
    } catch (err) {
      setSendError(err.message || "Không gửi được tin nhắn");
    } finally {
      busy.current = false;
      setSending(false);
    }
  };

  // isComposing: đang gõ dở dấu tiếng Việt, Enter lúc này là của bộ gõ
  const onKeyDown = (event) => {
    if (event.key === "Enter" && !event.shiftKey && !event.nativeEvent.isComposing) submit(event);
  };

  if (!data) {
    return (
      <section className="messages-conversation" aria-label="Nội dung hội thoại">
        {error ? (
          <div className="messages-welcome messages-state messages-state--error" role="alert">
            <p>{error}</p>
            <button type="button" onClick={retry}>Thử lại</button>
          </div>
        ) : (
          <div className="messages-welcome">Đang tải hội thoại...</div>
        )}
      </section>
    );
  }

  const otherName = asStore ? data.customerName : "RentWear";
  const otherInitials = asStore ? initials(data.customerName) : "RW";
  const seenId = messages.findLast((m) => m.fromStore === asStore && m.id <= data.otherLastReadId)?.id;

  return (
    <section className="messages-conversation" aria-label="Nội dung hội thoại">
      <header className="conversation-header">
        {onBack && (
          <button type="button" className="conversation-back" aria-label="Quay lại danh sách hội thoại" onClick={onBack}>
            <Icon name="i-chevron-right" size={18} />
          </button>
        )}
        <span className="message-avatar">{otherInitials}</span>
        <div>
          <h2>{otherName}</h2>
          <span>{asStore ? "Khách hàng" : "Hỗ trợ khách thuê"}</span>
        </div>
      </header>

      <div
        className="conversation-messages"
        ref={listRef}
        onScroll={({ currentTarget: node }) => {
          atBottom.current = node.scrollHeight - node.scrollTop - node.clientHeight < NEAR_BOTTOM;
          if (atBottom.current) setHasNew(false);
        }}
      >
        {data.hasOlder && (
          <button type="button" className="conversation-older" disabled={loadingOlder} onClick={loadOlder}>
            {loadingOlder ? "Đang tải..." : "Xem tin cũ hơn"}
          </button>
        )}
        {messages.length === 0 && (
          <div className="conversation-start">
            <span className="message-avatar">{otherInitials}</span>
            <strong>Bạn đang trò chuyện với {otherName}</strong>
            <p>Hỏi về size, tình trạng sản phẩm, lịch thuê hoặc đơn hàng của bạn.</p>
          </div>
        )}
        {messages.map((message) => {
          const mine = message.fromStore === asStore;
          return (
            <article key={message.id} className={`chat-message${mine ? " chat-message--mine" : ""}`}>
              {!mine && <span className="message-avatar message-avatar--small">{otherInitials}</span>}
              <div className="chat-message__content">
                {message.product && <ProductCard product={message.product} newTab={asStore} onOpen={onOpenProduct} />}
                <p className="chat-message__text">{message.content}</p>
                <time dateTime={message.createdAt}>
                  {asStore && mine && `${message.senderName} · `}
                  {chatTime(message.createdAt)}
                  {message.id === seenId && " · Đã xem"}
                </time>
              </div>
            </article>
          );
        })}
      </div>

      {hasNew && (
        <div className="conversation-new">
          <button type="button" onClick={toBottom}>Tin mới ↓</button>
        </div>
      )}

      <form className="conversation-composer" onSubmit={submit}>
        {(sendError || error) && <p className="conversation-error" role="alert">{sendError || error}</p>}
        {product && (
          <div className="conversation-product">
            <Thumbnail url={product.thumbnailUrl} />
            <span>
              <strong>{product.name}</strong>
              <b>{formatVND(product.pricePerDay)} <small>/ ngày</small></b>
            </span>
            <button type="button" aria-label="Bỏ sản phẩm này" onClick={onClearProduct}>×</button>
          </div>
        )}
        <textarea
          value={draft}
          onChange={(event) => setDraft(event.target.value)}
          onKeyDown={onKeyDown}
          readOnly={sending}
          maxLength={2000}
          rows={1}
          placeholder={product ? "Hỏi về sản phẩm này..." : "Nhập tin nhắn..."}
          aria-label="Nhập tin nhắn"
        />
        <button type="submit" disabled={!draft.trim() || sending}>
          {sending ? "..." : "Gửi"}
        </button>
      </form>
    </section>
  );
}

function Thumbnail({ url }) {
  return url ? (
    <img src={url} alt="" />
  ) : (
    <span className="chat-product-card__placeholder" aria-hidden="true">
      <Icon name="i-hanger" size={24} />
    </span>
  );
}

// Sản phẩm đã bị ẩn thì thẻ vẫn hiện nhưng không bấm được
function ProductCard({ product, newTab, onOpen }) {
  const body = (
    <>
      <strong className="chat-product-card__heading">{product.available ? "Sản phẩm" : "Sản phẩm không còn cho thuê"}</strong>
      <span className="chat-product-card__details">
        <Thumbnail url={product.thumbnailUrl} />
        <span>
          <strong>{product.name}</strong>
          <b>{formatVND(product.pricePerDay)} <small>/ ngày</small></b>
        </span>
      </span>
    </>
  );
  if (!product.available) return <div className="chat-product-card chat-product-card--off">{body}</div>;
  return (
    <Link
      className="chat-product-card"
      to={`/products/${product.slug}`}
      target={newTab ? "_blank" : undefined}
      onClick={onOpen}
      aria-label={`Xem sản phẩm ${product.name}`}
    >
      {body}
    </Link>
  );
}
