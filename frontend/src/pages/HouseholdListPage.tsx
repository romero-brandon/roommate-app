import { useEffect, useState } from 'react';
import { Link } from 'react-router';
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
        <main style={{ padding: 24, fontFamily: 'sans-serif' }}>
            <h1>My Households</h1>
            {loading && <p role="status">Loading households...</p>}
            {!loading && error && <p role="alert" style={{ color: 'red' }}>{error}</p>}
            {!loading && !error && (
                households.length === 0 ? (
                    <p>You aren't part of any households yet.</p>
                ) : (
                    <ul>
                        {households.map(household => (
                            <li key={household.id}>
                                <h2>
                                    <Link to={`/household/${household.id}`}>{household.name}</Link>
                                </h2>
                                <p>Role: {roleLabels[household.role] ?? household.role}</p>
                            </li>
                        ))}
                    </ul>
                )
            )}
        </main>
    );
}
