import { useCallback, useEffect, useState } from "react";
import { useOutletContext, useSearchParams } from "react-router-dom";
import { api } from "../../api/client.js";
import { chatTime, initials } from "../../chat/format.js";
import useChatThread from "../../chat/useChatThread.js";
import usePolling from "../../chat/usePolling.js";
import ChatThread from "../../components/chat/ChatThread.jsx";
import Icon from "../../components/Icon.jsx";
import Pagination from "../../components/Pagination.jsx";
import { toQuery } from "../../utils/query.js";
import "../../styles/messages.css";

const LIST_POLL_MS = 15_000;
const SEARCH_DELAY_MS = 300;

// Hộp thư cửa hàng (STAFF, ADMIN). Hội thoại đang mở nằm trên URL: ?conversation=5
export default function StaffMessagesPage() {
  const { refreshUnread } = useOutletContext();
  const [params, setParams] = useSearchParams();
  const selectedId = Number(params.get("conversation")) || null;
  const [search, setSearch] = useState("");
  const [filter, setFilter] = useState({ q: "", unread: false, page: 1 });
  const [data, setData] = useState(null); // PageResponse<ChatRow>
  const [error, setError] = useState("");

  useEffect(() => {
    const timer = setTimeout(() => {
      setFilter((f) => (f.q === search.trim() ? f : { ...f, q: search.trim(), page: 1 }));
    }, SEARCH_DELAY_MS);
    return () => clearTimeout(timer);
  }, [search]);

  const load = useCallback(async (active) => {
    try {
      const next = await api.get(`/staff/chats${toQuery(filter)}`);
      if (!active()) return;
      setData(next);
      setError("");
    } catch (err) {
      if (active()) setError(err.message || "Không tải được danh sách tin nhắn");
    }
  }, [filter]);
  const refreshList = usePolling(load, LIST_POLL_MS);

  const onRead = useCallback(() => {
    refreshList();
    refreshUnread();
  }, [refreshList, refreshUnread]);

  const filtering = filter.q || filter.unread;

  return (
    <div className="messages-page messages-page--dashboard">
      <header className="messages-heading">
        <div>
          <span className="messages-kicker">HỘP THƯ CỬA HÀNG</span>
          <h1>Tin nhắn với khách hàng</h1>
          <p>Trao đổi với khách hàng và hỗ trợ các yêu cầu thuê đồ.</p>
        </div>
      </header>

      <section className={`messages-panel${selectedId ? " has-conversation" : ""}`}>
        <aside className="messages-inbox" aria-label="Danh sách hội thoại">
          <div className="messages-inbox__top">
            <h2>Trao đổi</h2>
            <span>{data?.totalItems ?? 0}</span>
          </div>
          <label className="messages-search">
            <Icon name="i-search" size={17} />
            <input
              type="search"
              value={search}
              onChange={(event) => setSearch(event.target.value)}
              maxLength={100}
              placeholder="Tìm theo tên hoặc SĐT"
              aria-label="Tìm hội thoại theo tên hoặc số điện thoại"
            />
          </label>
          <label className="messages-unread-only">
            <input
              type="checkbox"
              checked={filter.unread}
              onChange={(event) => setFilter((f) => ({ ...f, unread: event.target.checked, page: 1 }))}
            />
            Chỉ hiện chưa đọc
          </label>

          {error && (
            <div className="messages-state messages-state--error" role="alert">
              <p>{error}</p>
              <button type="button" onClick={refreshList}>Thử lại</button>
            </div>
          )}
          {!data && !error && <p className="messages-state">Đang tải tin nhắn...</p>}
          {data?.items.length === 0 && !error && (
            <div className="messages-state">
              <span className="messages-empty-icon" aria-hidden="true">✉</span>
              <strong>{filtering ? "Không có hội thoại phù hợp" : "Chưa có tin nhắn nào"}</strong>
              {!filtering && <p>Hội thoại hiện ở đây sau khi khách gửi tin đầu tiên.</p>}
            </div>
          )}
          {data?.items.length > 0 && (
            <div className="messages-list">
              {data.items.map((row) => (
                <button
                  type="button"
                  key={row.id}
                  className={`message-preview${selectedId === row.id ? " is-active" : ""}`}
                  aria-current={selectedId === row.id}
                  onClick={() => setParams({ conversation: String(row.id) })}
                >
                  <span className="message-avatar">{initials(row.customerName)}</span>
                  <span className="message-preview__body">
                    <span className="message-preview__top">
                      <strong>{row.customerName}</strong>
                      <time dateTime={row.lastMessageAt}>{chatTime(row.lastMessageAt, true)}</time>
                    </span>
                    {row.lastProductName && <span className="message-preview__product">{row.lastProductName}</span>}
                    <span className="message-preview__bottom">
                      <span>{row.lastFromStore && "Cửa hàng: "}{row.lastMessage}</span>
                      {row.unreadCount > 0 && <b aria-label={`${row.unreadCount} tin chưa đọc`}>{row.unreadCount}</b>}
                    </span>
                  </span>
                </button>
              ))}
            </div>
          )}
          {data && <Pagination page={data.page} totalPages={data.totalPages} onChange={(page) => setFilter((f) => ({ ...f, page }))} />}
        </aside>

        {selectedId ? (
          <Conversation key={selectedId} id={selectedId} onRead={onRead} onSent={refreshList} onBack={() => setParams({})} />
        ) : (
          <section className="messages-conversation" aria-label="Nội dung hội thoại">
            <div className="messages-welcome">Chọn một hội thoại để xem và trả lời.</div>
          </section>
        )}
      </section>
    </div>
  );
}

function Conversation({ id, onRead, onSent, onBack }) {
  const thread = useChatThread(`/staff/chats/${id}`, { asStore: true, onRead });
  return <ChatThread thread={thread} asStore onSent={onSent} onBack={onBack} />;
}
