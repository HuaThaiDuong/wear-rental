import { Outlet } from "react-router-dom";
import { useAuth } from "./AuthContext.jsx";
import ForbiddenPage from "../pages/ForbiddenPage.jsx";

export default function RequireRole({ roles }) {
  const { user } = useAuth();

  if (!user || !roles.includes(user.role)) {
    return <ForbiddenPage />;
  }

  return <Outlet />;
}
