import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from "react";
import { api } from "../api/client.js";
import { useAuth } from "../auth/AuthContext.jsx";

const WishlistContext = createContext({ ids: new Set(), toggle: async () => {} });

// Mã các sản phẩm khách đã thích, để mọi thẻ sản phẩm biết tim nào đỏ mà chỉ gọi API một lần.
// Chưa đăng nhập, STAFF, ADMIN hoặc API lỗi thì coi như trống.
export function WishlistProvider({ children }) {
  const { user } = useAuth();
  const customerId = user?.role === "CUSTOMER" ? user.id : null;
  const [ids, setIds] = useState(() => new Set());
  const busy = useRef(new Set()); // đang gửi thì bỏ qua lần bấm tiếp theo của cùng sản phẩm

  useEffect(() => {
    let cancelled = false;
    setIds(new Set());
    if (customerId == null) return;
    api.get("/me/wishlist/ids")
      .then((list) => { if (!cancelled) setIds(new Set(list)); })
      .catch(console.warn);
    return () => { cancelled = true; };
  }, [customerId]);

  // Đổi màu tim ngay, API lỗi thì trả lại như cũ rồi ném lỗi cho nơi gọi
  const toggle = useCallback(async (productId) => {
    if (busy.current.has(productId)) return;
    busy.current.add(productId);
    const liked = ids.has(productId);
    const set = (on) => setIds((prev) => {
      const next = new Set(prev);
      if (on) next.add(productId);
      else next.delete(productId);
      return next;
    });
    set(!liked);
    try {
      if (liked) await api.del(`/me/wishlist/${productId}`);
      else await api.put(`/me/wishlist/${productId}`);
    } catch (err) {
      set(liked);
      throw err;
    } finally {
      busy.current.delete(productId);
    }
  }, [ids]);

  const value = useMemo(() => ({ ids, toggle }), [ids, toggle]);
  return <WishlistContext.Provider value={value}>{children}</WishlistContext.Provider>;
}

export function useWishlist() {
  return useContext(WishlistContext);
}
