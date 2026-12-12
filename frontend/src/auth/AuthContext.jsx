import { createContext, useContext, useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import { api, clearToken, getToken, setToken, setUnauthorizedHandler } from "../api/client.js";

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);
  const navigate = useNavigate();

  // Kiểm tra phiên đăng nhập khi mở ứng dụng
  useEffect(() => {
    let cancelled = false;
    if (!getToken()) {
      setLoading(false);
      return;
    }

    api.get("/me")
      .then((data) => {
        if (!cancelled) setUser(data);
      })
      .catch(() => {
        clearToken();
        if (!cancelled) setUser(null);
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
    setUnauthorizedHandler(() => {
      setUser(null);
      if (window.location.pathname !== "/login") {
        const current = window.location.pathname + window.location.search;
        navigate(`/login?redirect=${encodeURIComponent(current)}&reason=expired`, { replace: true });
      }
    });
    return () => setUnauthorizedHandler(null);
  }, [loading, navigate]);

  const login = (authResponse) => {
    setToken(authResponse.token);
    setUser(authResponse.user);
  };

  // onClick={logout} truyền vào click event, nên chỉ nhận chuỗi
  const logout = (redirectTo) => {
    clearToken();
    setUser(null);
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
    <AuthContext.Provider value={{ user, loading, login, logout, setUser }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  return useContext(AuthContext);
}
