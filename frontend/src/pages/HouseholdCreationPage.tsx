import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router';
import { request } from '../api';

type HouseholdView = {
    id: string;
    name: string;
    timeZone: string;
    createdAt: string;
};

export default function HouseholdCreationPage() {
    const navigate = useNavigate();
    const [name, setName] = useState('');
    const [error, setError] = useState<string | null>(null);
    const [submitting, setSubmitting] = useState(false);

    async function handleSubmit(e: FormEvent<HTMLFormElement>) {
        e.preventDefault();
        setError(null);
        setSubmitting(true);

        try {
            const householdName = name.trim();

            if (!householdName) {
                throw new Error('Enter a household name');
            }
            if ([...householdName].length > 80) {
                throw new Error('Household name must be 1 to 80 characters');
            }

            const household = await request<HouseholdView>('/households', {
                method: 'POST',
                body: JSON.stringify({
                    name: householdName,
                    timeZone: Intl.DateTimeFormat().resolvedOptions().timeZone,
                }),
            });

            navigate(`/household/${household.id}`, { replace: true });
        } catch (err) {
            setError(
                err instanceof Error
                    ? err.message
                    : 'Failed to create household'
            );
        } finally {
            setSubmitting(false);
        }
    }

    return (
        <main style={{ maxWidth: 360, margin: '48px auto', fontFamily: 'sans-serif' }}>
            <h1>Create household</h1>

            <form onSubmit={handleSubmit} style={{ display: 'grid', gap: 12 }}>
                <label htmlFor="household-name">Household name</label>
                <input
                    id="household-name"
                    type="text"
                    placeholder="Household name"
                    value={name}
                    onChange={e => setName(e.target.value)}
                    maxLength={80}
                    disabled={submitting}
                    required
                />

                {error && <p role="alert" style={{ color: 'red' }}>{error}</p>}

                <button type="submit" disabled={submitting}>
                    {submitting ? 'Creating…' : 'Create household'}
                </button>
            </form>
        </main>
    );
}
