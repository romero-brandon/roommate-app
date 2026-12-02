import { useEffect, useState, type FormEvent } from 'react';
import { useNavigate, useOutletContext } from 'react-router';
import { request } from '../api';
import type { HouseholdSummary } from './HouseholdHome';

type Message = {
    id: string;
    authorName: string;
    body: string;
    createdAt: string;
    pinned: boolean;
    awayStart: string | null;
    awayEnd: string | null;
};
type MessagePage = { items: Message[]; nextCursor: string | null };

export default function MessageBoard() {
    const household = useOutletContext<HouseholdSummary>();
    const navigate = useNavigate();
    const path = `/households/${household.id}/messages`;
    const canPin = household.role === 'owner' || household.role === 'admin';
    const [page, setPage] = useState<MessagePage | null>(null);
    const [draft, setDraft] = useState('');
    const [awayStart, setAwayStart] = useState('');
    const [awayEnd, setAwayEnd] = useState('');
    const length = Array.from(draft.trim()).length;
    const [error, setError] = useState('');
    const [busy, setBusy] = useState(false);
    const [revision, setRevision] = useState(0);

    useEffect(() => {
        const controller = new AbortController();
        request<MessagePage>(path, { signal: controller.signal })
            .then(result => {
                if (!controller.signal.aborted) setPage(result);
            })
            .catch(() => {
                if (!controller.signal.aborted) setError('Could not load the household messages.');
            });
        return () => controller.abort();
    }, [path, revision]);

    function reload() {
        setError('');
        setPage(null);
        setRevision(value => value + 1);
    }

    async function run(action: () => Promise<void>) {
        setBusy(true);
        setError('');
        try {
            await action();
        } catch (err) {
            setError(err instanceof Error ? err.message : 'Could not update the board');
        } finally {
            setBusy(false);
        }
    }

    function post(event: FormEvent) {
        event.preventDefault();
        void run(async () => {
            await request(path, {
                method: 'POST',
                body: JSON.stringify({ body: draft, away: awayStart ? { start: awayStart, end: awayEnd } : null }),
            });
            setDraft('');
            setAwayStart('');
            setAwayEnd('');
            reload();
        });
    }

    function togglePin(message: Message) {
        void run(async () => {
            await request(`${path}/${message.id}/pin`, {
                method: 'PUT', body: JSON.stringify({ pinned: !message.pinned }),
            });
            reload();
        });
    }

    function loadMore() {
        if (!page?.nextCursor) return;
        const cursor = encodeURIComponent(page.nextCursor);
        void run(async () => {
            const next = await request<MessagePage>(`${path}?cursor=${cursor}`);
            const ids = new Set(page.items.map(message => message.id));
            setPage({ items: [...page.items, ...next.items.filter(message => !ids.has(message.id))], nextCursor: next.nextCursor });
        });
    }

    return (
        <main className="page">
            <h1 className="page-greeting">Message Board</h1>
            <p>{household.name}</p>
            <form onSubmit={post} style={{ display: 'grid', gap: 8, maxWidth: 560, marginBlock: 20 }}>
                <label htmlFor="message-body">New message</label>
                <textarea id="message-body" rows={3} required value={draft} disabled={busy} aria-describedby="message-length"
                    onChange={event => setDraft(event.target.value)} />
                <small id="message-length" className={length > 2000 ? 'error-text' : undefined}>
                    {length} / 2,000 characters
                </small>
                <fieldset disabled={busy} style={{ display: 'flex', flexWrap: 'wrap', gap: 12 }}>
                    <legend>Away dates (optional)</legend>
                    <label>From <input type="date" value={awayStart} required={!!awayEnd}
                        onChange={event => setAwayStart(event.target.value)} /></label>
                    <label>Through <input type="date" value={awayEnd} required={!!awayStart} min={awayStart || undefined}
                        onChange={event => setAwayEnd(event.target.value)} /></label>
                </fieldset>
                <button type="submit" disabled={busy || !page || length === 0 || length > 2000}>Post message</button>
            </form>
            {error && <p role="alert" className="error-text">{error}</p>}
            {!page && !error && <p role="status">Loading messages…</p>}
            {page?.items.length === 0 && <p>No messages yet.</p>}
            {page?.items.map(message => (
                <article key={message.id} style={{ borderTop: '1px solid var(--border)', paddingBlock: 12 }}>
                    <strong>{message.authorName}</strong>{' · '}
                    <time dateTime={message.createdAt}>
                        {new Date(message.createdAt).toLocaleString(undefined, { timeZone: household.timeZone })}
                    </time>
                    {message.pinned && ' · Pinned'}
                    {message.awayStart && <p>Away: {message.awayStart} – {message.awayEnd}</p>}
                    <p style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>{message.body}</p>
                    {canPin && <button type="button" disabled={busy} onClick={() => togglePin(message)}>
                        {message.pinned ? 'Unpin' : 'Pin'}
                    </button>}
                </article>
            ))}
            {page?.nextCursor && <button type="button" disabled={busy} onClick={loadMore}>Load more</button>}
            <div className="household-actions">
                <button type="button" onClick={() => navigate(`/household/${household.id}`)}>
                    Back to household
                </button>
            </div>
        </main>
    );
}
