import { useCallback, useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { api } from "../api/client.js";
import { useAuth } from "../auth/AuthContext.jsx";
import { VN_OFFSET_MS, formatDate } from "../utils/dates.js";
import useDismiss from "../utils/useDismiss.js";
import Icon from "./Icon.jsx";
import "../styles/notifications.css";

const LIMIT = 10;
const POLL_MS = 60_000;

function formatRelativeTime(iso) {
  if (!iso) return "";
  const ms = new Date(iso).getTime();
  if (!Number.isFinite(ms)) return "";
  const diffSec = Math.max(0, Math.floor((Date.now() - ms) / 1000));
  const diffMin = Math.floor(diffSec / 60);
  if (diffMin < 1) return "Vừa xong";
  if (diffMin < 60) return `${diffMin} phút trước`;
  const diffHour = Math.floor(diffMin / 60);
  if (diffHour < 24) return `${diffHour} giờ trước`;
  const diffDay = Math.floor(diffHour / 24);
  if (diffDay <= 7) return `${diffDay} ngày trước`;
  const vnIso = new Date(ms + VN_OFFSET_MS).toISOString().slice(0, 10);
  return formatDate(vnIso);
}

export default function NotificationBell() {
  const { user, loading: authLoading } = useAuth();
  const navigate = useNavigate();
  const wrapRef = useRef(null);

  const [open, setOpen] = useState(false);
  const [unreadCount, setUnreadCount] = useState(0);
  const [items, setItems] = useState([]);
  const [page, setPage] = useState(1);
  const [totalPages, setTotalPages] = useState(1);
  const [listLoading, setListLoading] = useState(false);
  const [loadingMore, setLoadingMore] = useState(false);
  const [error, setError] = useState("");
  const [markingAll, setMarkingAll] = useState(false);

  useDismiss(open, wrapRef, setOpen);

  const loggedIn = !authLoading && Boolean(user);

  const fetchUnreadCount = useCallback(async () => {
    try {
      const res = await api.get("/me/notifications/unread-count");
      if (typeof res?.count === "number") {
        setUnreadCount(res.count);
      }
    } catch {
      // Lỗi polling bỏ qua im lặng, giữ số cũ
    }
  }, []);

  useEffect(() => {
    if (!loggedIn) return;
    fetchUnreadCount();

    const timer = setInterval(() => {
      if (document.visibilityState === "visible") {
        fetchUnreadCount();
      }
    }, POLL_MS);

    const onVisibility = () => {
      if (document.visibilityState === "visible") {
        fetchUnreadCount();
      }
    };
    document.addEventListener("visibilitychange", onVisibility);

    return () => {
      clearInterval(timer);
      document.removeEventListener("visibilitychange", onVisibility);
    };
  }, [loggedIn, fetchUnreadCount]);

  const loadPage = useCallback(async (targetPage, append = false) => {
    if (append) setLoadingMore(true);
    else setListLoading(true);
    setError("");

    try {
      const res = await api.get(`/me/notifications?page=${targetPage}&limit=${LIMIT}`);
      const nextItems = Array.isArray(res?.items) ? res.items : [];
      setItems((prev) => (append ? [...prev, ...nextItems] : nextItems));
      setPage(res?.page ?? targetPage);
      setTotalPages(res?.totalPages ?? 1);
      if (typeof res?.unreadCount === "number") {
        setUnreadCount(res.unreadCount);
      }
    } catch (err) {
      setError(err?.message || "Không tải được thông báo");
    } finally {
      if (append) setLoadingMore(false);
      else setListLoading(false);
    }
  }, []);

  if (!loggedIn) return null;

  function handleToggle() {
    const next = !open;
    setOpen(next);
    if (next) {
      loadPage(1, false);
    }
  }

  async function handleMarkAllRead() {
    if (markingAll || unreadCount === 0) return;
    setMarkingAll(true);
    try {
      await api.post("/me/notifications/read-all");
      setItems((prev) => prev.map((it) => ({ ...it, read: true })));
      setUnreadCount(0);
    } catch {
      // Giữ trạng thái cũ nếu lỗi
    } finally {
      setMarkingAll(false);
    }
  }

  function handleItemClick(item) {
    if (!item.read) {
      api.post(`/me/notifications/${item.id}/read`).catch(() => {});
      setItems((prev) => prev.map((it) => (it.id === item.id ? { ...it, read: true } : it)));
      setUnreadCount((c) => Math.max(0, c - 1));
    }
    setOpen(false);
    if (item.link) {
      navigate(item.link);
    }
  }

  const badgeText = unreadCount > 99 ? "99+" : String(unreadCount);

  return (
    <div className="nb-wrap" ref={wrapRef}>
      <button
        type="button"
        className="nb-btn"
        aria-label="Thông báo"
        aria-expanded={open}
        onClick={handleToggle}
      >
        <Icon name="i-bell" size={19} />
        {unreadCount > 0 && <span className="nb-badge">{badgeText}</span>}
      </button>

      {open && (
        <div className="nb-panel" role="dialog" aria-label="Danh sách thông báo">
          <div className="nb-head">
            <h3>Thông báo</h3>
            {unreadCount > 0 && (
              <button
                type="button"
                className="nb-readall"
                disabled={markingAll}
                onClick={handleMarkAllRead}
              >
                Đánh dấu đã đọc hết
              </button>
            )}
          </div>

          {listLoading ? (
            <div className="nb-state" role="status">
              Đang tải...
            </div>
          ) : error ? (
            <div className="nb-state" role="alert">
              <p className="nb-error">{error}</p>
              <button type="button" className="nb-retry" onClick={() => loadPage(1, false)}>
                Thử lại
              </button>
            </div>
          ) : items.length === 0 ? (
            <div className="nb-state">Chưa có thông báo</div>
          ) : (
            <>
              <div className="nb-list">
                {items.map((item) => (
                  <button
                    key={item.id}
                    type="button"
                    className={`nb-item ${item.read ? "" : "nb-item--unread"}`}
                    onClick={() => handleItemClick(item)}
                  >
                    {!item.read && <span className="nb-dot" aria-hidden="true" />}
                    <div className="nb-content">
                      <p className="nb-title">{item.title}</p>
                      <p className="nb-body">{item.body}</p>
                      <span className="nb-time">{formatRelativeTime(item.createdAt)}</span>
                    </div>
                  </button>
                ))}
              </div>
              {page < totalPages && (
                <button
                  type="button"
                  className="nb-more"
                  disabled={loadingMore}
                  onClick={() => loadPage(page + 1, true)}
                >
                  {loadingMore ? "Đang tải..." : "Xem thêm"}
                </button>
              )}
            </>
          )}
        </div>
      )}
    </div>
  );
}
