import { useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router';
import { request } from '../api';

type HouseholdSummary = {
    id: string;
    name: string;
    timeZone: string;
    role: string;
};

type InvitationView = {
    id: string;
    code: string;
    expiresAt: string;
};

export default function HouseholdHome() {
    const navigate = useNavigate();
    const { householdId } = useParams();
    const [household, setHousehold] = useState<HouseholdSummary | null>(null);
    const [invite, setInvite] = useState<InvitationView | null>(null);
    const [error, setError] = useState<string | null>(null);
    const [busy, setBusy] = useState(false);
    const [copied, setCopied] = useState(false);

    useEffect(() => {
        async function load() {
            try {
                const data = await request<HouseholdSummary>(`/households/${householdId}`);
                setHousehold(data);
            } catch (err) {
                showError(err, 'Failed to load household');
            }
        }
        load();
    }, [householdId]);

    function showError(err: unknown, fallback: string) {
        if (err instanceof Error) {
            setError(err.message);
        } else {
            setError(fallback);
        }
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
            showError(err, 'Failed to create invite');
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
            showError(err, 'Failed to revoke invite');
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

    if (!household) {
        return (
            <main style={{ padding: 24, fontFamily: 'sans-serif' }}>
                {error && <p role="alert" style={{ color: 'red' }}>{error}</p>}
                {!error && <p>Loading…</p>}
            </main>
        );
    }

    let isOwner = false;
    if (household.role === 'owner') {
        isOwner = true;
    }

    let copyLabel = 'Copy';
    if (copied) {
        copyLabel = 'Copied';
    }

    return (
        <main style={{ padding: 24, fontFamily: 'sans-serif' }}>
            <h1>{household.name}</h1>
            <button type="button" onClick={() => navigate(`/household/${household.id}/chores`)}>
                View chores
            </button>

            {error && <p role="alert" style={{ color: 'red' }}>{error}</p>}

            {isOwner && (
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
                            <button type="button" onClick={handleCopy}>{copyLabel}</button>
                            <button type="button" onClick={handleRevokeInvite} disabled={busy}>
                                Revoke
                            </button>
                        </div>
                    )}
                </section>
            )}
        </main>
    );
}