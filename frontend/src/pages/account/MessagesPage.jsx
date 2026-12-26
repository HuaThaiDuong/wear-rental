import { useEffect, useMemo, useRef, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import { useAuth } from "../../auth/AuthContext.jsx";
import Icon from "../../components/Icon.jsx";
import { formatVND } from "../../utils/format.js";
import "../../styles/messages.css";

const formatTime = (value) => {
  if (!value) return "";
  return new Intl.DateTimeFormat("vi-VN", { hour: "2-digit", minute: "2-digit" }).format(new Date(value));
};

const formatDate = (value) => {
  if (!value) return "";
  return new Intl.DateTimeFormat("vi-VN", { day: "2-digit", month: "2-digit" }).format(new Date(value));
};

const initials = (name = "") =>
  name.trim().split(/\s+/).slice(-2).map((part) => part[0]).join("").toUpperCase() || "?";

export default function MessagesPage({ floating = false, productId: productIdProp = null }) {
  const { user } = useAuth();
  const isStaff = user?.role === "STAFF" || user?.role === "ADMIN";
  const [searchParams, setSearchParams] = useSearchParams();
  const productId = floating ? productIdProp : Number(searchParams.get("productId")) || null;
  const requestedId = floating ? null : Number(searchParams.get("conversation")) || null;
  const [conversations, setConversations] = useState([]);
  const [selectedId, setSelectedId] = useState(requestedId);
  const [conversation, setConversation] = useState(null);
  const [search, setSearch] = useState("");
  const [draft, setDraft] = useState("");
  const [inboxLoading, setInboxLoading] = useState(true);
  const [detailLoading, setDetailLoading] = useState(false);
  const [startingConversation, setStartingConversation] = useState(false);
  const [sending, setSending] = useState(false);
  const [inboxError, setInboxError] = useState("");
  const [detailError, setDetailError] = useState("");
  const [sendError, setSendError] = useState("");
  const [startError, setStartError] = useState("");
  const [inboxReload, setInboxReload] = useState(0);
  const messagesRef = useRef(null);
  const stickToBottom = useRef(true);
  const initialSelectionMade = useRef(false);
  const startInFlight = useRef(false);
  const startedProductId = useRef(null);

  useEffect(() => {
    if (floating && !isStaff) {
      setInboxLoading(false);
      return undefined;
    }

    let cancelled = false;
    const loadInbox = () => {
      api.get("/messages")
        .then((items) => {
          if (cancelled) return;
          setConversations(items);
          setInboxError("");
          setSelectedId((current) => {
            if (current && items.some((item) => item.id === current)) return current;
            if (!initialSelectionMade.current) {
              initialSelectionMade.current = true;
              if (requestedId && items.some((item) => item.id === requestedId)) return requestedId;
              return items[0]?.id ?? null;
            }
            return current;
          });
          setInboxLoading(false);
        })
        .catch((error) => {
          if (!cancelled) {
            setInboxError(error.message || "Không tải được danh sách tin nhắn");
            setInboxLoading(false);
          }
        });
    };

    loadInbox();
    const timer = window.setInterval(loadInbox, 15000);
    return () => {
      cancelled = true;
      window.clearInterval(timer);
    };
  }, [floating, isStaff, requestedId, inboxReload]);

  useEffect(() => {
    if (!selectedId) {
      setConversation(null);
      setDetailLoading(false);
      return undefined;
    }

    let cancelled = false;
    const loadConversation = () => {
      api.get(`/messages/conversations/${selectedId}`)
        .then((data) => {
          if (!cancelled) {
            setConversation(data);
            setDetailError("");
            setDetailLoading(false);
          }
        })
        .catch((error) => {
          if (!cancelled) {
            setDetailError(error.message || "Không tải được hội thoại");
            setDetailLoading(false);
          }
        });
    };

    setDetailLoading(true);
    loadConversation();
    const timer = window.setInterval(loadConversation, 5000);
    return () => {
      cancelled = true;
      window.clearInterval(timer);
    };
  }, [selectedId]);

  useEffect(() => {
    if (stickToBottom.current && messagesRef.current) {
      messagesRef.current.scrollTop = messagesRef.current.scrollHeight;
    }
  }, [conversation?.messages]);

  const visibleConversations = useMemo(() => {
    const query = search.trim().toLocaleLowerCase("vi");
    if (!query) return conversations;
    return conversations.filter((item) =>
      `${item.otherUserName} ${item.productName ?? ""} ${item.lastMessage ?? ""}`
        .toLocaleLowerCase("vi")
        .includes(query),
    );
  }, [conversations, search]);
  const storeConversation = conversations[0] ?? null;

  const startConversation = async (contextProductId = productId) => {
    if (startInFlight.current) return;
    startInFlight.current = true;
    setStartingConversation(true);
    setStartError("");
    try {
      const created = await api.post("/messages/conversations", {
        ...(contextProductId ? { productId: contextProductId } : {}),
      });
      setConversation(created);
      setSelectedId(created.id);
      setConversations((items) => [
        {
          id: created.id,
          otherUserId: created.otherUserId,
          otherUserName: created.otherUserName,
          lastMessage: null,
          lastMessageAt: new Date().toISOString(),
          unreadCount: 0,
        },
        ...items.filter((item) => item.id !== created.id),
      ]);
      if (!floating) setSearchParams({ conversation: String(created.id) });
      setDetailError("");
    } catch (error) {
      setStartError(error.message || "Không thể kết nối với cửa hàng");
    } finally {
      startInFlight.current = false;
      setStartingConversation(false);
    }
  };

  useEffect(() => {
    if (!productId || requestedId || startedProductId.current === productId) return;
    startedProductId.current = productId;
    startConversation(productId);
  }, [productId, requestedId]);

  useEffect(() => {
    if (isStaff || productId || startError || selectedId
        || startingConversation || startInFlight.current) {
      return;
    }
    if (!floating && (inboxLoading || inboxError)) return;
    startConversation(null);
  }, [
    floating,
    isStaff,
    productId,
    startError,
    selectedId,
    startingConversation,
    inboxLoading,
    inboxError,
  ]);

  const sendMessage = async (event) => {
    event.preventDefault();
    const content = draft.trim();
    if (!content || !selectedId || sending) return;

    setSending(true);
    setSendError("");
    try {
      const sent = await api.post(`/messages/conversations/${selectedId}/messages`, { content });
      setDraft("");
      stickToBottom.current = true;
      setConversation((current) => current?.id === selectedId
        ? { ...current, messages: [...current.messages, sent] }
        : current);
      setConversations((items) => items.map((item) => item.id === selectedId
        ? { ...item, lastMessage: sent.content, lastMessageAt: sent.createdAt, unreadCount: 0 }
        : item));
    } catch (error) {
      setSendError(error.message || "Không gửi được tin nhắn");
    } finally {
      setSending(false);
    }
  };

  const selectConversation = (id) => {
    setSelectedId(id);
    setConversation(null);
    setDetailError("");
    setDraft("");
    stickToBottom.current = true;
    if (!floating) setSearchParams({ conversation: String(id) });
  };

  const onComposerKeyDown = (event) => {
    if (event.key === "Enter" && !event.shiftKey) {
      event.preventDefault();
      sendMessage(event);
    }
  };

  return (
    <main className={`container messages-page${floating ? " messages-page--widget" : ""}${isStaff ? " messages-page--dashboard" : ""}`}>
      {!floating && <header className="messages-heading">
        <div>
          <span className="messages-kicker">{isStaff ? "HỘP THƯ CỬA HÀNG" : "HỖ TRỢ TỪ CỬA HÀNG"}</span>
          <h1>Tin nhắn với cửa hàng</h1>
          <p>{isStaff
            ? "Trao đổi với khách hàng và hỗ trợ các yêu cầu thuê đồ."
            : "Trao đổi trực tiếp với RentWear về sản phẩm, lịch thuê và đơn hàng."}</p>
          {startError && (
            <p className="messages-heading__error" role="alert">{startError}</p>
          )}
        </div>
      </header>}

      <section className={`messages-panel${selectedId ? " has-conversation" : ""}${user?.role === "CUSTOMER" ? " messages-panel--customer" : ""}`}>
        {!floating && !isStaff && <aside className="messages-inbox" aria-label="Cuộc trò chuyện với cửa hàng">
          <div className="messages-inbox__top">
            <h2>Hộp thư</h2>
            <span>1</span>
          </div>
          <div className="messages-store-card">
            <span className="messages-store-card__logo">RW</span>
            <span>
              <strong>RentWear</strong>
              <small>Tư vấn thuê & hỗ trợ đơn hàng</small>
            </span>
          </div>
          {inboxLoading ? (
            <p className="messages-state">Đang tải tin nhắn...</p>
          ) : inboxError ? (
            <div className="messages-state messages-state--error" role="alert">
              <p>{inboxError}</p>
              <button type="button" onClick={() => {
                setInboxLoading(true);
                setInboxReload((value) => value + 1);
              }}>Thử lại</button>
            </div>
          ) : storeConversation ? (
            <div className="messages-list">
              <button
                type="button"
                className={`message-preview${selectedId === storeConversation.id ? " is-active" : ""}`}
                onClick={() => selectConversation(storeConversation.id)}
              >
                <span className="message-avatar">RW</span>
                <span className="message-preview__body">
                  <span className="message-preview__top">
                    <strong>RentWear</strong>
                    <time>{formatDate(storeConversation.lastMessageAt)}</time>
                  </span>
                  <span className="message-preview__product">Hỗ trợ khách thuê</span>
                  <span className="message-preview__bottom">
                    <span>{storeConversation.lastMessage || "Bắt đầu cuộc trò chuyện"}</span>
                    {storeConversation.unreadCount > 0 && <b>{storeConversation.unreadCount}</b>}
                  </span>
                </span>
              </button>
            </div>
          ) : (
            <div className="messages-state">
              <strong>{startError ? "Chưa thể mở cuộc trò chuyện" : "Chưa có tin nhắn"}</strong>
              <p>Nhắn RentWear để được tư vấn về sản phẩm và đơn thuê.</p>
              <button type="button" onClick={() => startConversation(null)} disabled={startingConversation}>
                {startingConversation ? "Đang kết nối..." : startError ? "Thử lại" : "Nhắn cửa hàng"}
              </button>
            </div>
          )}
        </aside>}

        {isStaff && <aside className="messages-inbox" aria-label="Danh sách hội thoại">
          <div className="messages-inbox__top">
            <h2>Trao đổi</h2>
            <span>{conversations.length}</span>
          </div>
          <div className="messages-store-card">
            <span className="messages-store-card__logo">RW</span>
            <span>
              <strong>RentWear</strong>
              <small>Tư vấn thuê & hỗ trợ đơn hàng</small>
            </span>
          </div>
          <label className="messages-search">
            <Icon name="i-search" size={17} />
            <input
              type="search"
              value={search}
              onChange={(event) => setSearch(event.target.value)}
              placeholder="Tìm hội thoại"
              aria-label="Tìm hội thoại"
            />
          </label>

          {inboxLoading ? (
            <p className="messages-state">Đang tải tin nhắn...</p>
          ) : inboxError ? (
            <div className="messages-state messages-state--error" role="alert">
              <p>{inboxError}</p>
              <button type="button" onClick={() => {
                setInboxLoading(true);
                setInboxReload((value) => value + 1);
              }}>Thử lại</button>
            </div>
          ) : visibleConversations.length === 0 ? (
            <div className="messages-state">
              <span className="messages-empty-icon" aria-hidden="true">✉</span>
              <strong>{search ? "Không tìm thấy tin nhắn" : "Chưa có tin nhắn nào"}</strong>
              {!search && <p>Khách hàng sẽ thấy hội thoại tại đây sau khi bắt đầu chat với cửa hàng.</p>}
            </div>
          ) : (
            <div className="messages-list">
              {visibleConversations.map((item) => (
                <button
                  type="button"
                  key={item.id}
                  className={`message-preview${selectedId === item.id ? " is-active" : ""}`}
                  onClick={() => selectConversation(item.id)}
                >
                  <span className="message-avatar">{initials(item.otherUserName)}</span>
                  <span className="message-preview__body">
                    <span className="message-preview__top">
                      <strong>{item.otherUserName}</strong>
                      <time>{formatDate(item.lastMessageAt)}</time>
                    </span>
                    {item.productName && <span className="message-preview__product">{item.productName}</span>}
                    <span className="message-preview__bottom">
                      <span>{item.lastMessage || "Bắt đầu cuộc trò chuyện"}</span>
                      {item.unreadCount > 0 && <b>{item.unreadCount}</b>}
                    </span>
                  </span>
                </button>
              ))}
            </div>
          )}
        </aside>}

        <section className="messages-conversation" aria-label="Nội dung hội thoại">
          {!selectedId ? (
            floating ? (
              <div className={`messages-welcome${startError ? " messages-state--error" : ""}`}>
                {startError ? (
                  <>
                    <p>{startError}</p>
                    <button type="button" onClick={() => startConversation(productId)}>Thử lại</button>
                  </>
                ) : (
                  <p>Đang mở cuộc trò chuyện...</p>
                )}
              </div>
            ) : startError ? (
              <div className="messages-welcome messages-state--error" role="alert">
                <p>{startError}</p>
                <button type="button" onClick={() => startConversation(null)}>Thử lại</button>
              </div>
            ) : (
              <div className="messages-welcome">
                <p>Đang mở cuộc trò chuyện...</p>
              </div>
            )
          ) : detailError && !conversation ? (
            <div className="messages-welcome messages-state--error" role="alert">
              <p>{detailError}</p>
              <button type="button" onClick={() => selectConversation(selectedId)}>Thử lại</button>
            </div>
          ) : detailLoading && !conversation ? (
            <div className="messages-welcome">Đang tải hội thoại...</div>
          ) : conversation ? (
            <>
              <header className="conversation-header">
                {isStaff && (
                  <button
                    type="button"
                    className="conversation-back"
                    aria-label="Quay lại danh sách hội thoại"
                    onClick={() => {
                      setSelectedId(null);
                      setSearchParams({});
                    }}
                  >
                    <Icon name="i-chevron-right" size={18} />
                  </button>
                )}
                <span className="message-avatar">{user?.role === "CUSTOMER" ? "RW" : initials(conversation.otherUserName)}</span>
                <div>
                  <h2>{user?.role === "CUSTOMER" ? "RentWear" : conversation.otherUserName}</h2>
                  <span>{user?.role === "CUSTOMER" ? "Hỗ trợ khách thuê" : "Khách hàng"}</span>
                </div>
              </header>

              <div
                className="conversation-messages"
                ref={messagesRef}
                onScroll={(event) => {
                  const node = event.currentTarget;
                  stickToBottom.current = node.scrollHeight - node.scrollTop - node.clientHeight < 48;
                }}
              >
                {conversation.messages.length === 0 ? (
                  <div className="conversation-start">
                    <span className="message-avatar">{user?.role === "CUSTOMER" ? "RW" : initials(conversation.otherUserName)}</span>
                    <strong>{user?.role === "CUSTOMER" ? "Bạn đang trò chuyện với RentWear" : `Bạn đang trò chuyện với ${conversation.otherUserName}`}</strong>
                    <p>Hỏi về size, tình trạng sản phẩm, lịch thuê hoặc đơn hàng của bạn.</p>
                  </div>
                ) : (
                  conversation.messages.map((message) => (
                    <article
                      key={message.id}
                      className={`chat-message${message.mine ? " chat-message--mine" : ""}`}
                    >
                      {!message.mine && <span className="message-avatar message-avatar--small">{initials(message.senderName)}</span>}
                      <div className="chat-message__content">
                        {message.type === "PRODUCT" && message.product ? (
                          <>
                            <Link
                              className="chat-product-card"
                              to={`/products/${message.product.slug}`}
                              aria-label={`Xem sản phẩm ${message.product.name}`}
                            >
                              <strong className="chat-product-card__heading">Sản phẩm</strong>
                              <span className="chat-product-card__details">
                                {message.product.thumbnailUrl ? (
                                  <img src={message.product.thumbnailUrl} alt="" />
                                ) : (
                                  <span className="chat-product-card__placeholder" aria-hidden="true">
                                    <Icon name="i-hanger" size={24} />
                                  </span>
                                )}
                                <span>
                                  <strong>{message.product.name}</strong>
                                  <b>{formatVND(message.product.pricePerDay)} <small>/ ngày</small></b>
                                </span>
                              </span>
                            </Link>
                            <p className="chat-message__text">{message.content}</p>
                          </>
                        ) : (
                          <p className="chat-message__text">{message.content}</p>
                        )}
                        <time>{formatTime(message.createdAt)}</time>
                      </div>
                    </article>
                  ))
                )}
              </div>

              <form className="conversation-composer" onSubmit={sendMessage}>
                {detailError && <p className="conversation-error" role="alert">{detailError}</p>}
                {sendError && <p className="conversation-error" role="alert">{sendError}</p>}
                <textarea
                  value={draft}
                  onChange={(event) => setDraft(event.target.value)}
                  onKeyDown={onComposerKeyDown}
                  maxLength={2000}
                  rows={1}
                  placeholder="Nhập tin nhắn..."
                  aria-label="Nhập tin nhắn"
                />
                <button type="submit" disabled={!draft.trim() || sending} aria-label="Gửi tin nhắn">
                  {sending ? "..." : "Gửi"}
                </button>
              </form>
            </>
          ) : null}
        </section>
      </section>

    </main>
  );
}
