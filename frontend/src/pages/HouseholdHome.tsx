import { useEffect, useState } from 'react';
import { Outlet, useNavigate, useOutletContext, useParams } from 'react-router';
import { request } from '../api';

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
            .then(setHousehold)
            .catch(err => {
                if (!controller.signal.aborted) {
                    setError(err instanceof Error ? err.message : 'Failed to load household');
                }
            });
        return () => controller.abort();
    }, [householdId]);

    if (!household) {
        return (
            <main style={{ padding: 24, fontFamily: 'sans-serif' }}>
                {error ? <p role="alert" style={{ color: 'red' }}>{error}</p> : <p>Loading…</p>}
            </main>
        );
    }

    return <Outlet context={household} />;
}

export default function HouseholdHome() {
    const household = useOutletContext<HouseholdSummary>();
    const navigate = useNavigate();

    return (
        <main style={{ padding: 24, fontFamily: 'sans-serif' }}>
            <h1>{household.name}</h1>
            <button type="button" onClick={() => navigate(`/household/${household.id}/chores`)}>
                View chores
            </button>
            {household.role === 'owner' && (
                <button type="button" onClick={() => navigate('settings')}>
                    Household Settings
                </button>
            )}
        </main>
    );
}
