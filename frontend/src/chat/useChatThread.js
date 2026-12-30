import { useCallback, useRef, useState } from "react";
import { api } from "../api/client.js";
import usePolling from "./usePolling.js";

const POLL_MS = 5_000;

// Ghép theo id, cũ trước. Tin vừa gửi về lại trong lượt hỏi sau cũng không hiện hai lần
const merge = (a, b) =>
  [...new Map([...a, ...b].map((m) => [m.id, m])).values()].sort((x, y) => x.id - y.id);

// Một hội thoại đang mở trên màn hình. path: "/me/chat" hoặc "/staff/chats/5", đổi path thì dựng lại bằng key.
// asStore: đang xem với tư cách cửa hàng. onRead: vừa đánh dấu đã đọc xong.
export default function useChatThread(path, { asStore = false, onRead } = {}) {
  const [data, setData] = useState(null); // ChatThread, null là chưa tải xong lần đầu
  const [error, setError] = useState("");
  const [loadingOlder, setLoadingOlder] = useState(false);
  // Tin mới nhất đã nhận từ lượt hỏi. Không tính tin mình vừa gửi: tin của bên kia có thể đứng ngay trước nó
  const cursor = useRef(null);
  const unread = useRef(null); // id cần đánh dấu đã đọc, gửi lỗi thì lượt sau gửi lại

  const poll = useCallback(async (active) => {
    try {
      const first = cursor.current === null;
      const next = await api.get(first ? path : `${path}?afterId=${cursor.current}`);
      if (!active()) return;
      cursor.current = next.messages.at(-1)?.id ?? cursor.current;
      setData((prev) => ({
        ...next,
        messages: merge(prev?.messages ?? [], next.messages),
        hasOlder: first ? next.hasOlder : prev.hasOlder,
      }));
      setError("");
      if (first || next.messages.some((m) => m.fromStore !== asStore)) unread.current = cursor.current;
    } catch (err) {
      if (active()) setError(err.message);
      return;
    }

    // Lượt hỏi chỉ chạy khi khung chat đang mở; tab có thể vừa bị ẩn trong lúc chờ trả lời
    if (unread.current === null || document.visibilityState !== "visible") return;
    try {
      await api.post(`${path}/read`, { lastMessageId: unread.current });
      unread.current = null;
      onRead?.();
    } catch {
      // Lượt sau gửi lại
    }
  }, [path, asStore, onRead]);
  const retry = usePolling(poll, POLL_MS);

  const loadOlder = async () => {
    setLoadingOlder(true);
    try {
      const older = await api.get(`${path}?beforeId=${data.messages[0].id}`);
      setData((prev) => ({ ...prev, messages: merge(older.messages, prev.messages), hasOlder: older.hasOlder }));
      setError("");
    } catch (err) {
      setError(err.message);
    } finally {
      setLoadingOlder(false);
    }
  };

  // Lỗi thì ném ra cho ô nhập giữ nguyên chữ
  const send = async (content, productId) => {
    const sent = await api.post(`${path}/messages`, { content, productId });
    setData((prev) => ({ ...prev, messages: merge(prev.messages, [sent]) }));
  };

  return { data, error, retry, loadingOlder, loadOlder, send };
}
