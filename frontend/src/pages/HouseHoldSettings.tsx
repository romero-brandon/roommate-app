import { useEffect, useState } from 'react';
import { Navigate, useOutletContext } from 'react-router';
import { request } from '../api';
import type { ChoreOptions, Member } from '../chores';
import type { HouseholdSummary } from './HouseholdHome';

type InvitationView = {
    id: string;
    code: string;
    expiresAt: string;
};

function HouseholdMembers({ householdId }: { householdId: string }) {
    const [members, setMembers] = useState<Member[] | null>(null);
    const [error, setError] = useState<string | null>(null);

    useEffect(() => {
        const controller = new AbortController();
        request<ChoreOptions>(`/households/${householdId}/chores/options`, { signal: controller.signal })
            .then(options => setMembers(options.members))
            .catch(() => {
                if (!controller.signal.aborted) setError('Could not load household members.');
            });
        return () => controller.abort();
    }, [householdId]);

    return (
        <section>
            <h2>Household members</h2>
            {error && <p role="alert">{error}</p>}
            {!error && members === null && <p role="status">Loading members...</p>}
            {members?.length === 0 && <p>No active members.</p>}
            {members && members.length > 0 && (
                <ul>
                    {members.map(member => <li key={member.userId}>{member.name}</li>)}
                </ul>
            )}
        </section>
    );
}

export default function HouseholdSettings() {
    const household = useOutletContext<HouseholdSummary>();
    const householdId = household.id;
    const [invite, setInvite] = useState<InvitationView | null>(null);
    const [error, setError] = useState<string | null>(null);
    const [busy, setBusy] = useState(false);
    const [copied, setCopied] = useState(false);

    if (household.role !== 'owner') {
        return <Navigate to={`/household/${householdId}`} replace />;
    }

    async function handleCreateInvite() {
        setError(null);
        setCopied(false);
        setBusy(true);
        try {
            const created = await request<InvitationView>(
                `/households/${householdId}/invitations`,
                { method: 'POST' }
            );
            setInvite(created);
        } catch (err) {
            setError(err instanceof Error ? err.message : 'Failed to create invite');
        } finally {
            setBusy(false);
        }
    }

    async function handleRevokeInvite() {
        if (!invite) {
            return;
        }
        setError(null);
        setBusy(true);
        try {
            await request<void>(
                `/households/${householdId}/invitations/${invite.id}`,
                { method: 'DELETE' }
            );
            setInvite(null);
        } catch (err) {
            setError(err instanceof Error ? err.message : 'Failed to revoke invite');
        } finally {
            setBusy(false);
        }
    }

    async function handleCopy() {
        if (!invite) {
            return;
        }
        await navigator.clipboard.writeText(invite.code);
        setCopied(true);
    }

    return (
        <main style={{ padding: 24, fontFamily: 'sans-serif' }}>
            <h1>Household Settings</h1>
            <p>{household.name}</p>
            <HouseholdMembers householdId={householdId} />
            {error && <p role="alert" style={{ color: 'red' }}>{error}</p>}
            <section style={{ marginTop: 24 }}>
                <h2>Invite a roommate</h2>
                <button type="button" onClick={handleCreateInvite} disabled={busy}>
                    Create invite code
                </button>

                {invite && (
                    <div style={{ marginTop: 12 }}>
                        <p>Share this code. It won't be shown again.</p>
                        <code style={{ fontSize: 18 }}>{invite.code}</code>
                        <p>Expires {new Date(invite.expiresAt).toLocaleString()}</p>
                        <button type="button" onClick={handleCopy}>{copied ? 'Copied' : 'Copy'}</button>
                        <button type="button" onClick={handleRevokeInvite} disabled={busy}>
                            Revoke
                        </button>
                    </div>
                )}
            </section>
        </main>
    );
}
