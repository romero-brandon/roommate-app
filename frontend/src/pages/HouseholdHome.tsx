import { useEffect, useState } from 'react';
import { Outlet, useNavigate, useOutletContext, useParams } from 'react-router';
import { request } from '../api';
import { saveCurrentHousehold } from '../currentHousehold';

export type HouseholdSummary = {
    id: string;
    name: string;
    timeZone: string;
    role: string;
};

export function HouseholdLayout() {
    const { householdId } = useParams();
    return <HouseholdLoader key={householdId} householdId={householdId!} />;
}

function HouseholdLoader({ householdId }: { householdId: string }) {
    const [household, setHousehold] = useState<HouseholdSummary | null>(null);
    const [error, setError] = useState<string | null>(null);

    useEffect(() => {
        const controller = new AbortController();
        request<HouseholdSummary>(`/households/${householdId}`, { signal: controller.signal })
            .then(loaded => {
                setHousehold(loaded);
                // Remember this as the current household for the account sidebar.
                saveCurrentHousehold({ id: loaded.id, name: loaded.name });
            })
            .catch(err => {
                if (!controller.signal.aborted) {
                    if (err instanceof Error) {
                        setError(err.message);
                    } else {
                        setError('Failed to load household');
                    }
                }
            });
        return () => controller.abort();
    }, [householdId]);

    if (!household) {
        if (error) {
            return (
                <main className="page">
                    <p role="alert" className="error-text">{error}</p>
                </main>
            );
        }
        return (
            <main className="page">
                <p>Loading…</p>
            </main>
        );
    }

    return <Outlet context={household} />;
}

export default function HouseholdHome() {
    const household = useOutletContext<HouseholdSummary>();
    const navigate = useNavigate();

    return (
        <main className="page">
            <h1 className="page-greeting">Welcome to {household.name}</h1>
            <div className="household-actions">
                <button type="button" onClick={() => navigate(`/household/${household.id}/chores`)}>
                    View chores
                </button>
                <button type="button" onClick={() => navigate('message-board')}>
                    Message Board
                </button>
                {household.role === 'owner' && (
                    <button type="button" onClick={() => navigate('settings')}>
                        Household Settings
                    </button>
                )}
            </div>
        </main>
    );
}
