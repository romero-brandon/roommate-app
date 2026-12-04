import { useEffect, useState, type FormEvent } from 'react';
import { useOutletContext } from 'react-router';
import PlannerPage from '../PlannerPage';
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
    const path = `/households/${household.id}/messages`;
    const canPin = household.role === 'owner' || household.role === 'admin';
    const [page, setPage] = useState<MessagePage | null>(null);
    const [composing, setComposing] = useState(false);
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

    function closeComposer() {
        setComposing(false);
        setDraft('');
        setAwayStart('');
        setAwayEnd('');
    }

    function post(event: FormEvent) {
        event.preventDefault();
        void run(async () => {
            await request(path, {
                method: 'POST',
                body: JSON.stringify({ body: draft, away: awayStart ? { start: awayStart, end: awayEnd } : null }),
            });
            closeComposer();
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
            // A roommate might unpin a post between page loads, so it can show up again here.
            const ids = new Set(page.items.map(message => message.id));
            setPage({ items: [...page.items, ...next.items.filter(message => !ids.has(message.id))], nextCursor: next.nextCursor });
        });
    }

    return (
        <PlannerPage title="Message board" context={household.name}
            actions={!composing && <button className="planner-primary" type="button" onClick={() => setComposing(true)}>
                New message
            </button>}
            back={{ to: `/household/${household.id}`, label: 'Back to household' }}>
            {error && <p role="alert" className="planner-error">{error}</p>}
            <div>
                {composing && <section className="planner-section" aria-labelledby="compose-heading">
                    <h2 id="compose-heading">New message</h2>
                    <form onSubmit={post} className="planner-form">
                        <textarea id="message-body" rows={4} autoFocus required value={draft} disabled={busy}
                            aria-labelledby="compose-heading" aria-describedby="message-length"
                            onChange={event => setDraft(event.target.value)} />
                        <small id="message-length" className={length > 2000 ? 'planner-error' : 'planner-note'}>
                            {length} / 2,000 characters
                        </small>
                        <fieldset disabled={busy} className="planner-fields-inline">
                            <legend>Away dates (optional)</legend>
                            <label className="planner-field">From <input type="date" value={awayStart} required={!!awayEnd}
                                onChange={event => setAwayStart(event.target.value)} /></label>
                            <label className="planner-field">Through <input type="date" value={awayEnd} required={!!awayStart}
                                min={awayStart || undefined} onChange={event => setAwayEnd(event.target.value)} /></label>
                        </fieldset>
                        <div className="planner-actions">
                            <button className="planner-primary" type="submit" disabled={busy || !page || length === 0 || length > 2000}>
                                Post
                            </button>
                            <button className="planner-secondary" type="button" disabled={busy} onClick={closeComposer}>Cancel</button>
                        </div>
                    </form>
                </section>}
                <section className="planner-section" aria-labelledby="messages-heading">
                    <h2 id="messages-heading">Messages</h2>
                    {!page && !error && <p role="status">Loading messages…</p>}
                    {page?.items.length === 0 && <p>No messages yet.</p>}
                    {page?.items.map(message => (
                        <article key={message.id} className="planner-message">
                            <header className="planner-message-header">
                                <strong>{message.authorName}</strong>
                                <time dateTime={message.createdAt}>
                                    {new Date(message.createdAt).toLocaleString(undefined, { timeZone: household.timeZone })}
                                </time>
                                {message.pinned && <span className="planner-note">Pinned</span>}
                            </header>
                            {message.awayStart && <p className="planner-note">Away from {message.awayStart} through {message.awayEnd}</p>}
                            <p className="planner-message-body">{message.body}</p>
                            {canPin && <button className="planner-secondary" type="button" disabled={busy} onClick={() => togglePin(message)}>
                                {message.pinned ? 'Unpin' : 'Pin'}
                            </button>}
                        </article>
                    ))}
                    {page?.nextCursor && (
                        <button className="planner-secondary" type="button" disabled={busy} onClick={loadMore}>Load more</button>
                    )}
                </section>
            </div>
        </PlannerPage>
    );
}
