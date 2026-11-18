import { useEffect, useState } from 'react';
import { Navigate, useOutletContext } from 'react-router';
import { request } from '../api';
import type { HouseholdSummary } from './HouseholdHome';

type InvitationView = {
    id: string;
    code: string;
    expiresAt: string;
};

type Role = 'member' | 'admin' | 'owner';
type Member = { id: string; username: string; role: Role; version: number };
type MemberPage = { items: Member[]; nextCursor: string | null };
const roleNames = { owner: 'Owner', admin: 'Administrator', member: 'Member' };

function HouseholdMembers({ householdId }: { householdId: string }) {
    const [members, setMembers] = useState<Member[] | null>(null);
    const [error, setError] = useState<string | null>(null);
    const [saving, setSaving] = useState<string | null>(null);
    const membersPath = `/households/${householdId}/members`;

    useEffect(() => {
        const controller = new AbortController();
        async function loadMembers() {
            const all: Member[] = [];
            let cursor: string | null = null;
            do {
                const query: string = cursor ? `?cursor=${encodeURIComponent(cursor)}` : '';
                const page: MemberPage = await request(membersPath + query, { signal: controller.signal });
                all.push(...page.items);
                cursor = page.nextCursor;
            } while (cursor);
            if (!controller.signal.aborted) setMembers(all.sort((a, b) => a.username.localeCompare(b.username)));
        }
        loadMembers().catch(() => {
            if (!controller.signal.aborted) setError('Could not load household members.');
        });
        return () => controller.abort();
    }, [membersPath]);

    async function changeRole(member: Member) {
        setSaving(member.id);
        setError(null);
        try {
            const updated = await request<Member>(`${membersPath}/${member.id}`, {
                method: 'PATCH',
                body: JSON.stringify({ role: member.role === 'member' ? 'admin' : 'member', expectedVersion: member.version }),
            });
            setMembers(current => current?.map(row => row.id === updated.id ? updated : row) ?? null);
        } catch (err) {
            setError(err instanceof Error ? err.message : 'Could not change role.');
        } finally {
            setSaving(null);
        }
    }

    return (
        <section>
            <h2>Household members</h2>
            {error && <p role="alert">{error}</p>}
            {!error && members === null && <p role="status">Loading members...</p>}
            {members?.length === 0 && <p>No active members.</p>}
            {members && members.length > 0 && (
                <ul>
                    {members.map(member => (
                        <li key={member.id}>
                            {member.username} — {roleNames[member.role]}{' '}
                            {member.role !== 'owner' && (
                                <button type="button" disabled={saving !== null} onClick={() => changeRole(member)}>
                                    {saving === member.id ? 'Saving…' : member.role === 'member'
                                        ? 'Promote to Administrator' : 'Demote to Member'}
                                </button>
                            )}
                        </li>
                    ))}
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
