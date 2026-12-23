import { Navigate, Outlet, useLocation } from "react-router-dom";
import { useAuth } from "./AuthContext.jsx";

export default function RequireAuth() {
  const { user, loading, endReason } = useAuth();
  const location = useLocation();

  if (loading) {
    return (
      <main className="container flow-page">
        <p className="status-text">Đang tải...</p>
      </main>
    );
  }

  if (!user) {
    const redirect = encodeURIComponent(location.pathname + location.search);
    const reason = endReason ? `&reason=${endReason}` : "";
    return <Navigate to={`/login?redirect=${redirect}${reason}`} replace />;
  }

  return <Outlet />;
}
