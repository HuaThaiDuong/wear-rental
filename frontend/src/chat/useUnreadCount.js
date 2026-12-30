import { useCallback, useState } from "react";
import { api } from "../api/client.js";
import usePolling from "./usePolling.js";

const POLL_MS = 30_000;

// Số chưa đọc ở mục "Tin nhắn". path: "/me/chat" (khách) hoặc "/staff/chats" (nhân viên), null thì không hỏi
export default function useUnreadCount(path) {
  const [count, setCount] = useState(0);

  const load = useCallback(async (active) => {
    try {
      const data = await api.get(`${path}/unread-count`);
      if (active()) setCount(data.count);
    } catch {
      // Lỗi khi hỏi định kỳ thì giữ số cũ
    }
  }, [path]);
  const refresh = usePolling(path ? load : null, POLL_MS);

  return [path ? count : 0, refresh];
}
