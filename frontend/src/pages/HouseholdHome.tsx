import { useEffect, useState } from 'react';
import { Link, Outlet, useOutletContext, useParams } from 'react-router';
import PlannerPage from '../PlannerPage';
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
        return (
            <PlannerPage title="Household" back={{ to: '/households', label: 'Back to households' }}>
                {error
                    ? <p role="alert" className="planner-error">{error}</p>
                    : <p role="status" className="planner-empty">Loading household…</p>}
            </PlannerPage>
        );
    }

    return <Outlet context={household} />;
}

export default function HouseholdHome() {
    const household = useOutletContext<HouseholdSummary>();

    return (
        <PlannerPage title={household.name} back={{ to: '/households', label: 'Back to households' }}>
            <ul className="planner-links" role="list" aria-label="Household tools">
                <li>
                    <Link className="planner-row-link" to={`/household/${household.id}/chores`}>
                        <span className="planner-row-title">Chores</span>
                        <span className="planner-note">See assignments and what’s due.</span>
                    </Link>
                </li>
                <li>
                    <Link className="planner-row-link" to="message-board">
                        <span className="planner-row-title">Message board</span>
                        <span className="planner-note">Share updates and away dates.</span>
                    </Link>
                </li>
                {household.role === 'owner' && (
                    <li>
                        <Link className="planner-row-link" to="settings">
                            <span className="planner-row-title">Household settings</span>
                            <span className="planner-note">Manage members and invite roommates.</span>
                        </Link>
                    </li>
                )}
            </ul>
        </PlannerPage>
    );
}
