import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router';
import PlannerPage from '../PlannerPage';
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
                    // Everyone's chore deadlines use the time zone of the roommate who creates the household.
                    timeZone: Intl.DateTimeFormat().resolvedOptions().timeZone,
                }),
            });

            navigate(`/household/${household.id}`, { replace: true });
        } catch (err) {
            if (err instanceof Error) {
                setError(err.message);
            } else {
                setError('Failed to create household');
            }
        } finally {
            setSubmitting(false);
        }
    }

    let buttonLabel = 'Create';
    if (submitting) {
        buttonLabel = 'Creating…';
    }

    return (
        <PlannerPage title="Create a household" narrow back={{ to: '/home', label: 'Back to home' }}>
            <form className="planner-form" onSubmit={handleSubmit}>
                <div className="planner-field">
                    <label htmlFor="household-name">Household name</label>
                    <input
                        id="household-name"
                        type="text"
                        value={name}
                        onChange={e => setName(e.target.value)}
                        maxLength={80}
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
