import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router';
import { request } from '../api';

type HouseholdSummary = {
    id: string;
    name: string;
    timeZone: string;
    role: string;
};

export default function JoinHouseholdPage() {
    const navigate = useNavigate();
    const [code, setCode] = useState('');
    const [error, setError] = useState<string | null>(null);
    const [submitting, setSubmitting] = useState(false);

    async function handleSubmit(e: FormEvent<HTMLFormElement>) {
        e.preventDefault();
        setError(null);
        setSubmitting(true);

        try {
            const trimmed = code.trim();
            if (!trimmed) {
                throw new Error('Enter an invite code');
            }

            const household = await request<HouseholdSummary>('/households/join', {
                method: 'POST',
                body: JSON.stringify({ code: trimmed }),
            });

            navigate(`/household/${household.id}`, { replace: true });
        } catch (err) {
            if (err instanceof Error) {
                setError(err.message);
            } else {
                setError('Failed to join household');
            }
        } finally {
            setSubmitting(false);
        }
    }

    let buttonLabel = 'Join';
    if (submitting) {
        buttonLabel = 'Joining…';
    }

    return (
        <main className="page">
            <form className="name-form" onSubmit={handleSubmit}>
                <label htmlFor="invite-code" className="pill-label">Enter Invite Code</label>

                <div className="name-form-fields">
                    <input
                        id="invite-code"
                        type="text"
                        value={code}
                        onChange={e => setCode(e.target.value)}
                        disabled={submitting}
                        required
                    />

                    {error && <p role="alert" className="error-text">{error}</p>}

                    <button type="submit" disabled={submitting}>
                        {buttonLabel}
                    </button>
                </div>
            </form>
        </main>
    );
}
