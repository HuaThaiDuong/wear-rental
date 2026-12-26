import { createContext, useContext, useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import { api, clearToken, getToken, setToken, setUnauthorizedHandler } from "../api/client.js";

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);
  // Vì sao phiên trước kết thúc ("revoked" | "expired"), để RequireAuth đưa về đúng câu thông báo ở trang đăng nhập
  const [endReason, setEndReason] = useState(null);
  const navigate = useNavigate();

  // Kiểm tra phiên đăng nhập khi mở ứng dụng
  useEffect(() => {
    let cancelled = false;
    const token = getToken();
    if (!token) {
      setLoading(false);
      return;
    }

    api.get("/me")
      .then((data) => {
        if (!cancelled) setUser(data);
      })
      .catch((err) => {
        // Tab khác vừa đăng nhập lại thì giữ token mới của tab đó
        if (getToken() === token) clearToken();
        if (cancelled) return;
        setUser(null);
        if (err?.code === "TOKEN_REVOKED") setEndReason("revoked");
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, []);

  // Chỉ đăng ký xử lý 401 sau khi đã kiểm tra /me xong
  useEffect(() => {
    if (loading) return;
    setUnauthorizedHandler((code) => {
      const reason = code === "TOKEN_REVOKED" ? "revoked" : "expired";
      setUser(null);
      setEndReason(reason);
      if (window.location.pathname !== "/login") {
        const current = window.location.pathname + window.location.search;
        navigate(`/login?redirect=${encodeURIComponent(current)}&reason=${reason}`, { replace: true });
      }
    });
    return () => setUnauthorizedHandler(null);
  }, [loading, navigate]);

  const login = (authResponse) => {
    setToken(authResponse.token);
    setUser(authResponse.user);
    setEndReason(null);
  };

  // onClick={logout} truyền vào click event, nên chỉ nhận chuỗi
  const logout = (redirectTo) => {
    clearToken();
    setUser(null);
    setEndReason(null);
    if (typeof redirectTo === "string") {
      navigate(redirectTo, { replace: true });
    } else {
      navigate("/");
    }
  };

  // Chờ kiểm tra /me xong mới render trang để tránh API khác bị 401 do token cũ
  if (loading) {
    return (
      <main className="container flow-page">
        <p className="status-text">Đang tải...</p>
      </main>
    );
  }

  return (
    <AuthContext.Provider value={{ user, loading, endReason, login, logout, setUser }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  return useContext(AuthContext);
}
