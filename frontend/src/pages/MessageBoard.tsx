import { useNavigate, useOutletContext } from 'react-router';
import type { HouseholdSummary } from './HouseholdHome';

export default function MessageBoard() {
    const household = useOutletContext<HouseholdSummary>();
    const navigate = useNavigate();

    return (
        <main className="page">
            <h1 className="page-greeting">Message Board</h1>
            <p>The message board for {household.name} is coming soon.</p>
            <div className="household-actions">
                <button type="button" onClick={() => navigate(`/household/${household.id}`)}>
                    Back to household
                </button>
            </div>
        </main>
    );
}
