import { useNavigate } from 'react-router';

export default function HouseholdHome() {
    const navigate = useNavigate();

    return (
        <main style={{ padding: 24, fontFamily: 'sans-serif' }}>
            <h1>Household home</h1>
            <button type="button" onClick={() => navigate('/chores/create')}>
                Create chore
            </button>
        </main>
    );
}