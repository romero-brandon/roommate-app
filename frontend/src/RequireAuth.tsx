import { Navigate, Outlet } from "react-router";
import { useAuth } from "./auth";

export default function RequireAuth() {
    const { user, loading } = useAuth();
    if (loading) return <main className="planner-page"><div className="planner-content" role="status">Loading…</div></main>;
    if (!user) return <Navigate to="/login" replace />;
    return <Outlet />;
}