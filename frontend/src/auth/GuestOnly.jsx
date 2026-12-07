import { Navigate, Outlet } from "react-router-dom";
import { useAuth } from "./AuthContext.jsx";

export default function GuestOnly() {
  const { user, loading } = useAuth();

  if (loading) {
    return (
      <main className="container flow-page">
        <p className="status-text">Đang tải...</p>
      </main>
    );
  }

  if (user) {
    return <Navigate to="/" replace />;
  }

  return <Outlet />;
}
