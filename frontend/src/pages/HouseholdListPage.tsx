import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import PlannerPage from '../PlannerPage';
import { request } from '../api';

type HouseholdSummary = {
    id: string;
    name: string;
    timeZone: string;
    role: string;
};

const roleLabels: Record<string, string> = {
    owner: 'Owner',
    admin: 'Administrator',
    member: 'Member',
};

export default function HouseholdListPage() {
    const [households, setHouseholds] = useState<HouseholdSummary[]>([]);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);

    useEffect(() => {
        const controller = new AbortController();

        async function load() {
            try {
                const data = await request<HouseholdSummary[]>('/households', {
                    signal: controller.signal,
                });
                if (!controller.signal.aborted) setHouseholds(data);
            } catch (err) {
                if (!controller.signal.aborted) {
                    setError(err instanceof Error ? err.message : 'Failed to load households');
                }
            } finally {
                if (!controller.signal.aborted) setLoading(false);
            }
        }

        load();
        return () => controller.abort();
    }, []);

    return (
        <PlannerPage title="My households" back={{ to: '/home', label: 'Back to home' }}
            actions={<>
                <Link className="planner-secondary" to="/household/join">Join a household</Link>
                <Link className="planner-primary" to="/household/create">Create a household</Link>
            </>}>
            {loading && <p className="planner-empty" role="status">Loading households…</p>}
            {!loading && error && <p className="planner-error" role="alert">{error}</p>}
            {!loading && !error && (
                households.length === 0 ? (
                    <p className="planner-empty">You haven’t joined a household yet.</p>
                ) : (
                    <ul className="planner-links" role="list" aria-label="Households">
                        {households.map(household => (
                            <li key={household.id}>
                                <Link className="planner-row-link" to={`/household/${household.id}`}>
                                    <span className="planner-row-title">{household.name}</span>
                                    <span className="planner-note">{roleLabels[household.role] ?? household.role}</span>
                                </Link>
                            </li>
                        ))}
                    </ul>
                )
            )}
        </PlannerPage>
    );
}
