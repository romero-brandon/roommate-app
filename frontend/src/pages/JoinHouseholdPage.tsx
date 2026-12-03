import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router';
import PlannerPage from '../PlannerPage';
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
        <PlannerPage title="Join a household" narrow back={{ to: '/home', label: 'Back to home' }}>
            <form className="planner-form" onSubmit={handleSubmit}>
                <div className="planner-field">
                    <label htmlFor="invite-code">Invite code</label>
                    <input
                        id="invite-code"
                        type="text"
                        value={code}
                        onChange={e => setCode(e.target.value)}
                        disabled={submitting}
                        required
                    />
                </div>
                {error && <p role="alert" className="planner-error">{error}</p>}
                <button className="planner-primary" type="submit" disabled={submitting}>
                    {buttonLabel}
                </button>
            </form>
        </PlannerPage>
    );
}
