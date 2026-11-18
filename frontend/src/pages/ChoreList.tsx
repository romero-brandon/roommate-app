import { useEffect, useState, type FormEvent } from "react";
import { Link, useParams } from "react-router";
import { request } from "../api";
import { useAuth } from "../auth";
import {
  chorePaths, displayTime, frequencies, localDateTime, useChoreRequestKey,
  type ChoreOptions, type Frequency, type HistoryItem, type Occurrence,
} from "../chores";
import RotationMembers from "./RotationMembers";
import "./chores.css";

type Action = "edit" | "assignment" | "rotation";
type View = "pending" | "completed" | "canceled" | "history";
type Panel = { action: Action; chore: Occurrence };

const statusLabels = {
  OPEN: "Open", OVERDUE: "Overdue", UNASSIGNED: "Unassigned", COMPLETED: "✓ Completed", CANCELED: "Canceled",
};

export default function ChoreList() {
  const { householdId } = useParams();
  const { api, page } = chorePaths(householdId);
  const { user } = useAuth();
  const [options, setOptions] = useState<ChoreOptions>();
  const [chores, setChores] = useState<Occurrence[]>([]);
  const [history, setHistory] = useState<HistoryItem[]>([]);
  const [view, setView] = useState<View>("pending");
  const [mine, setMine] = useState(false);
  const [panel, setPanel] = useState<Panel>();
  const [revision, setRevision] = useState(0);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");
  const requestKey = useChoreRequestKey();

  useEffect(() => {
    const controller = new AbortController();
    request<ChoreOptions>(`${api}/chores/options`, { signal: controller.signal })
      .then(setOptions)
      .catch((err: Error) => { if (!controller.signal.aborted) setError(err.message); });
    return () => controller.abort();
  }, [api]);

  useEffect(() => {
    const controller = new AbortController();
    const fetchData = view === "history"
      ? request<HistoryItem[]>(`${api}/history`, { signal: controller.signal }).then(setHistory)
      : request<Occurrence[]>(`${api}/chores?mine=${mine}`, { signal: controller.signal }).then(setChores);
    fetchData
      .catch((err: Error) => { if (!controller.signal.aborted) setError(err.message); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [api, mine, revision, view]);

  async function mutate(path: string, method: string, body?: object) {
    const payload = body === undefined ? undefined : JSON.stringify(body);
    const useKey = path.endsWith("/complete") || path.endsWith("/undo");
    setSaving(true);
    setError("");
    try {
      await request(`${api}${path}`, {
        method,
        body: payload,
        headers: useKey ? requestKey.headerFor(`${api}${path}${payload}`) : undefined,
      });
      if (useKey) requestKey.clear();
      setPanel(undefined);
      setLoading(true);
      setRevision((value) => value + 1);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not update the chore.");
    } finally {
      setSaving(false);
    }
  }

  const visible = chores.filter(({ status }) => {
    if (view === "completed") return status === "COMPLETED";
    if (view === "canceled") return status === "CANCELED";
    return status !== "CANCELED" && status !== "COMPLETED";
  });
  const zone = options?.timeZone ?? "UTC";

  return (
    <main className="chore-page">
      {householdId && <Link to={`/household/${householdId}`}>Back to household</Link>}
      <h1>Household chores</h1>
      <div className="chore-actions">
        {options?.canManage && <Link to={`${page}/create`}>Create chore</Link>}
        <label>
          View{" "}
          <select value={view} onChange={(event) => {
            setLoading(true);
            setError("");
            setPanel(undefined);
            setView(event.target.value as View);
          }}>
            <option value="pending">Pending chores</option>
            <option value="completed">Completed chores</option>
            <option value="canceled">Canceled chores</option>
            <option value="history">History</option>
          </select>
        </label>
        {view !== "history" && (
          <label>
            <input type="checkbox" checked={mine} onChange={(event) => {
              setLoading(true);
              setError("");
              setPanel(undefined);
              setMine(event.target.checked);
            }} />
            My chores
          </label>
        )}
      </div>
      {error && <p role="alert">{error}</p>}
      {loading && <p role="status">Loading…</p>}
      {!loading && !error && view !== "history" && visible.length === 0 && <p>No chores in this view.</p>}
      {!loading && !error && view === "history" && history.length === 0 && <p>No completion history yet.</p>}
      {!loading && view === "history" && (
        <ol className="chore-items">
          {history.map((item) => (
            <li key={item.id} className="chore-item">
              <h2>{item.choreName}</h2>
              <p>{item.kind === "UNDO" ? "Completion undone" : "Completed"} by {item.actorName ?? "Unknown"}</p>
              <p>Assigned to {item.assigneeName ?? "Unassigned"} · {displayTime(item.occurredAt, zone)}</p>
              {item.undone && <p>Undone</p>}
              {item.canceled && <p>Canceled</p>}
            </li>
          ))}
        </ol>
      )}
      {!loading && view !== "history" && (
        <ul className="chore-items">
          {visible.map((chore) => {
            const isManager = options?.canManage === true;
            const isAssignee = chore.assigneeId === user?.id;
            const canEdit = isManager || isAssignee || chore.creatorId === user?.id;
            const canComplete = chore.assigneeId !== null && (isManager || isAssignee);
            const unfinished = chore.status !== "COMPLETED" && chore.status !== "CANCELED";
            const path = `/occurrences/${chore.occurrenceId}`;
            const version = { version: chore.version };
            return (
              <li key={chore.occurrenceId} className="chore-item" data-status={chore.status}>
                <h2>{chore.name}</h2>
                {chore.description && <p>{chore.description}</p>}
                <p>{statusLabels[chore.status]} · {chore.assigneeName ?? "No assignee"}</p>
                {chore.dueDate && <p>Due {displayTime(chore.dueDate, zone)} ({zone})</p>}
                {chore.recurrence !== "NONE" && (
                  <p>{frequencies.find(([value]) => value === chore.recurrence)?.[1]}
                    {chore.rotationPaused && " · Rotation paused"}
                  </p>
                )}
                <div className="chore-actions">
                  {unfinished && canComplete && (
                    <button disabled={saving} onClick={() => void mutate(`${path}/complete`, "POST", version)}>
                      Complete
                    </button>
                  )}
                  {canComplete && chore.undoAvailable && (
                    <button disabled={saving} onClick={() => void mutate(`${path}/undo`, "POST", version)}>
                      Undo completion
                    </button>
                  )}
                  {unfinished && canEdit && (
                    <button disabled={saving} onClick={() => setPanel({ action: "edit", chore })}>Edit</button>
                  )}
                  {unfinished && isManager && (
                    <button disabled={saving} onClick={() => setPanel({ action: "assignment", chore })}>Assign</button>
                  )}
                  {chore.status !== "CANCELED" && canEdit && (
                    <button disabled={saving} onClick={() => {
                      if (window.confirm(`Cancel this occurrence of “${chore.name}”?`)) {
                        void mutate(`${path}/cancel`, "POST", version);
                      }
                    }}>Cancel occurrence</button>
                  )}
                  {isManager && chore.status !== "CANCELED" && !chore.seriesCanceled && (
                    <button disabled={saving} onClick={() => setPanel({ action: "rotation", chore })}>
                      {chore.rotationPaused ? "Resume rotation" : "Set recurrence"}
                    </button>
                  )}
                  {isManager && chore.recurrence !== "NONE" && (
                    <button disabled={saving} onClick={() => {
                      if (window.confirm(`Cancel the “${chore.name}” series and all unfinished occurrences?`)) {
                        void mutate(`/chores/${chore.id}/cancel`, "POST");
                      }
                    }}>Cancel series</button>
                  )}
                </div>
                {options && panel?.chore.occurrenceId === chore.occurrenceId && (
                  <ChoreActionForm key={panel.action} panel={panel} options={options} saving={saving}
                    dismiss={() => setPanel(undefined)} mutate={mutate} />
                )}
              </li>
            );
          })}
        </ul>
      )}
    </main>
  );
}

type FormProps = {
  panel: Panel;
  options: ChoreOptions;
  saving: boolean;
  dismiss: () => void;
  mutate: (path: string, method: string, body?: object) => Promise<void>;
};

function ChoreActionForm({ panel: { action, chore }, options, saving, dismiss, mutate }: FormProps) {
  const [frequency, setFrequency] = useState<Frequency>(chore.recurrence);
  const [members, setMembers] = useState<string[]>([]);
  const path = `/occurrences/${chore.occurrenceId}`;

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const values = new FormData(event.currentTarget);
    if (action === "edit") {
      void mutate(path, "PATCH", {
        name: values.get("name"), description: values.get("description") || null,
        dueDate: values.get("dueDate") || null, version: chore.version,
      });
    } else if (action === "assignment") {
      void mutate(`${path}/assignment`, "POST", {
        assigneeId: values.get("assignee") || null, version: chore.version,
      });
    } else if (chore.rotationPaused) {
      void mutate(`/chores/${chore.id}/rotation/resume`, "POST", {
        start: values.get("start"), members, nextMember: values.get("nextMember"),
      });
    } else {
      void mutate(`/chores/${chore.id}/rotation`, "PUT", { frequency, start: values.get("start") || null, members });
    }
  }

  return (
    <form className="chore-form" onSubmit={submit}>
      {action === "edit" && (
        <>
          <label>Name<input name="name" defaultValue={chore.name} required minLength={2} maxLength={60} /></label>
          <label>
            Description<textarea name="description" defaultValue={chore.description ?? ""} maxLength={500} />
          </label>
          <label>
            Due date ({options.timeZone})
            <input name="dueDate" type="datetime-local" defaultValue={localDateTime(chore.dueDate, options.timeZone)} />
          </label>
        </>
      )}
      {action === "assignment" && (
        <label>
          Assignee
          <select name="assignee" defaultValue={chore.assigneeId ?? ""}>
            <option value="">Unassigned</option>
            {options.members.map((member) => <option key={member.userId} value={member.userId}>{member.name}</option>)}
          </select>
        </label>
      )}
      {action === "rotation" && (
        <>
          {!chore.rotationPaused && (
            <label>
              Repeats
              <select value={frequency} onChange={(event) => setFrequency(event.target.value as Frequency)}>
                {frequencies.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
              </select>
            </label>
          )}
          {frequency !== "NONE" && (
            <>
              <label>Next occurrence ({options.timeZone})<input name="start" type="datetime-local" required /></label>
              <RotationMembers members={options.members} selected={members} onChange={setMembers} />
              {chore.rotationPaused && (
                <label>
                  Who goes next?
                  <select name="nextMember" required>
                    {members.map((id) => (
                      <option key={id} value={id}>{options.members.find((member) => member.userId === id)?.name}</option>
                    ))}
                  </select>
                </label>
              )}
            </>
          )}
        </>
      )}
      <div className="chore-actions">
        <button type="submit" disabled={saving || (action === "rotation" && frequency !== "NONE" && members.length === 0)}>
          {saving ? "Saving…" : "Save"}
        </button>
        <button type="button" onClick={dismiss}>Close</button>
      </div>
    </form>
  );
}
