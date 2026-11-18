import { useNavigate } from "react-router";
import { useAuth } from "../auth";

export default function HomePage() {
    const { user, logout } = useAuth();
    const navigate = useNavigate();

    async function handleLogout() {
        await logout();
        navigate('/login', { replace: true });
    }
    return (
        <main style={{ padding: 24, fontFamily: 'sans-serif' }}>
            <h1>Home</h1>
            <p>Logged in as {user?.username}</p>
            <button type="button" onClick={() => navigate('/households')}>
                View my households
            </button>
            <button type="button" onClick={() => navigate('/household/create')}>
                Create household
            </button>
            <button type="button" onClick={() => navigate('/household/join')}>
                Join household
            </button>
            <button onClick={handleLogout}>
                Log out
            </button>
        </main>
    )
}
