import { Navigate, Outlet } from "react-router-dom";
import { ROUTES } from "../routes";
import { useAuth } from "./auth-context";
import { AuthLoader } from "./AuthLoader";

// For pages meant only for signed-out users (login); a signed-in user goes to the dashboard
export const GuestRoute = () => {
  const { user, loading } = useAuth();

  if (loading) {
    return <AuthLoader />;
  }

  if (user) {
    return <Navigate to={ROUTES.dashboard} replace />;
  }

  return <Outlet />;
};
