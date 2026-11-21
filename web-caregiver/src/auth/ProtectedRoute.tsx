import { Navigate, Outlet } from "react-router-dom";
import { ROUTES } from "../routes";
import { useAuth } from "./auth-context";
import { AuthLoader } from "./AuthLoader";

// Lets only signed-in users through; others go to the login screen.
// While Firebase restores the session after a refresh, the loader keeps the user on the current page
export const ProtectedRoute = () => {
  const { user, loading } = useAuth();

  if (loading) {
    return <AuthLoader />;
  }

  if (!user) {
    return <Navigate to={ROUTES.login} replace />;
  }

  return <Outlet />;
};
