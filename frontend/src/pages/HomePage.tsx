import { useNavigate } from "react-router";
import { useAuth } from "../auth";

export default function HomePage() {
    const { user } = useAuth();
    const navigate = useNavigate();

    return (
        <main className="page">
            <h1 className="page-greeting">Welcome, {user?.username}</h1>
            <div className="home-tiles">
                <button type="button" className="home-tile" onClick={() => navigate('/household/create')}>
                    Create
                </button>
                <button type="button" className="home-tile" onClick={() => navigate('/household/join')}>
                    Join
                </button>
            </div>
        </main>
    )
}
