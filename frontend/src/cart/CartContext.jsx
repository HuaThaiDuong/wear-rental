import { createContext, useCallback, useContext, useEffect, useRef, useState } from "react";
import { api } from "../api/client.js";
import { useAuth } from "../auth/AuthContext.jsx";

const CartContext = createContext({ count: 0, refresh: () => {} });

// Số dòng trong giỏ cho icon giỏ ở Header. Chỉ khách (CUSTOMER) mới gọi GET /api/me/cart;
// chưa đăng nhập, STAFF, ADMIN hoặc API lỗi thì count = 0. Đổi tài khoản thì tự gọi lại.
// Trang nào sửa giỏ (thêm, đổi số lượng, xóa) thì gọi refresh().
export function CartProvider({ children }) {
  const { user } = useAuth();
  const customerId = user?.role === "CUSTOMER" ? user.id : null;
  const [count, setCount] = useState(0);
  const seq = useRef(0); // bỏ kết quả của lần gọi cũ (vd đăng xuất khi đang chờ)

  const refresh = useCallback(async () => {
    const mine = ++seq.current;
    if (customerId == null) {
      setCount(0);
      return;
    }
    let next = 0;
    try {
      const data = await api.get("/me/cart");
      next = data?.count ?? 0;
    } catch {
      // API lỗi (hoặc chưa có) thì coi như giỏ trống
    }
    if (mine === seq.current) setCount(next);
  }, [customerId]);

  useEffect(() => {
    refresh();
  }, [refresh]);

  return <CartContext.Provider value={{ count, refresh }}>{children}</CartContext.Provider>;
}

export function useCart() {
  return useContext(CartContext);
}
