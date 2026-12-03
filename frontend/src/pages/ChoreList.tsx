import { useEffect, useState, type FormEvent } from "react";
import { Link, useParams } from "react-router";
import PlannerPage from "../PlannerPage";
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

const emptyMessages = {
  pending: { all: "No pending chores for this household.", mine: "No pending chores are assigned to you." },
  completed: { all: "No chores have been completed yet.", mine: "None of your assigned chores have been completed." },
  canceled: { all: "No chores have been canceled.", mine: "None of your assigned chores have been canceled." },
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
  const [now, setNow] = useState(() => new Date());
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
    const { signal } = controller;
    let refreshTimer: number | undefined;

    async function fetchData(background = false) {
      try {
        if (view === "history") {
          const items = await request<HistoryItem[]>(`${api}/history`, { signal });
          if (!signal.aborted) setHistory(items);
        } else {
          const occurrences = await request<Occurrence[]>(`${api}/chores?mine=${mine}`, { signal });
          if (!signal.aborted) setChores(occurrences);
        }
      } catch (err) {
        if (!background) {
          if (!signal.aborted) setError(err instanceof Error ? err.message : "Could not load chores.");
          return;
        }
      } finally {
        if (!signal.aborted && !background) setLoading(false);
      }

      if (!signal.aborted && view === "pending") {
        setNow(new Date());
        refreshTimer = window.setTimeout(() => void fetchData(true), 60_000);
      }
    }

    void fetchData();
    return () => {
      controller.abort();
      window.clearTimeout(refreshTimer);
    };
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

  const zone = options?.timeZone ?? "UTC";
  const householdDate = new Intl.DateTimeFormat(undefined, {
    timeZone: zone, year: "numeric", month: "numeric", day: "numeric",
  });
  const today = householdDate.format(now);
  const visible = chores.filter(({ status, recurrence, seriesCanceled, completedAt }) => {
    if (view === "completed") return status === "COMPLETED";
    if (view === "canceled") return status === "CANCELED";
    if (status === "CANCELED") return false;
    if (status !== "COMPLETED") return true;
    return view === "pending" && options !== undefined && recurrence !== "NONE" && !seriesCanceled
      && completedAt !== null && householdDate.format(new Date(completedAt)) === today;
  });

  const emptyMessage = view === "history"
    ? "Completed chores and undone completions will appear here."
    : view === "pending" && !mine && chores.length === 0
      ? "No chores have been added to this household yet."
      : emptyMessages[view][mine ? "mine" : "all"];

  return (
    <PlannerPage title="Household chores"
      back={householdId ? { to: `/household/${householdId}`, label: "Back to household" } : { to: "/home", label: "Back to home" }}
      actions={options?.canManage && <Link className="planner-primary" to={`${page}/create`}>Create chore</Link>}>
      <div className="planner-toolbar">
        <div className="planner-filters">
          <label className="planner-filter">
            View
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
            <label className="planner-filter planner-mine">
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
        <p className="planner-zone">Times in {zone.replaceAll("_", " ")}</p>
      </div>
      {error && <p className="planner-error" role="alert">{error}</p>}
      {loading && <p className="planner-empty" role="status">Loading {view === "history" ? "history" : "chores"}…</p>}
      {!loading && !error && (view === "history" ? history.length === 0 : visible.length === 0) && (
        <p className="planner-empty" role="status">{emptyMessage}</p>
      )}
      {!loading && view === "history" && history.length > 0 && (
        <ol className="planner-history" role="list" aria-label="Chore history">
          {history.map((item) => (
            <li key={item.id} className="planner-event">
              <time className="planner-event-time" dateTime={item.occurredAt}>{displayTime(item.occurredAt, zone)}</time>
              <div>
                <h2>{item.choreName}</h2>
                <p>
                  {item.kind === "UNDO" ? "Completion undone" : "Completed"} by <strong>{item.actorName ?? "Unknown user"}</strong>
                </p>
                <p className="planner-meta">
                  {item.assigneeName ? `Assigned to ${item.assigneeName}` : "Unassigned"}
                  {item.undone && " · Undone"}
                  {item.canceled && " · Canceled"}
                </p>
              </div>
            </li>
          ))}
        </ol>
      )}
      {!loading && view !== "history" && visible.length > 0 && (
        <>
          <div className="planner-columns" aria-hidden="true">
            <span>Chore</span><span>Assigned to</span><span>Due</span><span>Actions</span>
          </div>
          <ul className="planner-list" role="list" aria-label="Chores">
            {visible.map((chore) => {
              const isManager = options?.canManage === true;
              const isAssignee = chore.assigneeId === user?.id;
              const canEdit = isManager || isAssignee || chore.creatorId === user?.id;
              const canComplete = chore.assigneeId !== null && (isManager || isAssignee);
              const unfinished = chore.status !== "COMPLETED" && chore.status !== "CANCELED";
              const path = `/occurrences/${chore.occurrenceId}`;
              const version = { version: chore.version };
              const canCancelOccurrence = chore.status !== "CANCELED" && canEdit;
              const canSetRotation = isManager && chore.status !== "CANCELED" && !chore.seriesCanceled;
              const canCancelSeries = isManager && chore.recurrence !== "NONE";
              const hasMoreActions = (unfinished && (canEdit || isManager))
                || canCancelOccurrence || canSetRotation || canCancelSeries;
              return (
                <li key={chore.occurrenceId} className="planner-row">
                  <div className="planner-chore">
                    <h2>{chore.name}</h2>
                    {chore.description && <p className="planner-description">{chore.description}</p>}
                    {chore.recurrence !== "NONE" && (
                      <p className="planner-meta">{frequencies.find(([value]) => value === chore.recurrence)?.[1]}
                        {chore.rotationPaused && " · Rotation paused"}
                      </p>
                    )}
                  </div>
                  <div className="planner-assignee">
                    <span className="planner-cell-label">Assigned to</span>
                    {isAssignee ? <strong>You</strong> : chore.assigneeName ?? "Unassigned"}
                  </div>
                  <div className="planner-due">
                    <span className="planner-cell-label">Due</span>
                    {chore.dueDate
                      ? <time dateTime={chore.dueDate}>{displayTime(chore.dueDate, zone)}</time>
                      : <span className="planner-meta">No due date</span>}
                    {chore.status === "OVERDUE" && <strong className="planner-overdue">Overdue</strong>}
                    {view === "pending" && chore.status === "COMPLETED" && (
                      <strong className="planner-completed-today">Completed today</strong>
                    )}
                  </div>
                  <div className="planner-action-cell">
                    {unfinished && canComplete && (
                      <button className="planner-primary" disabled={saving}
                        onClick={() => void mutate(`${path}/complete`, "POST", version)}>
                        Complete
                      </button>
                    )}
                    {canComplete && chore.undoAvailable && (
                      <button className="planner-secondary" disabled={saving}
                        onClick={() => void mutate(`${path}/undo`, "POST", version)}>
                        Undo completion
                      </button>
                    )}
                    {hasMoreActions && (
                      <details className="planner-more">
                        <summary aria-label={`More actions for ${chore.name}`}>More</summary>
                        <div className="planner-more-actions">
                          {unfinished && canEdit && (
                            <button disabled={saving} onClick={() => setPanel({ action: "edit", chore })}>Edit</button>
                          )}
                          {unfinished && isManager && (
                            <button disabled={saving} onClick={() => setPanel({ action: "assignment", chore })}>Assign</button>
                          )}
                          {canSetRotation && (
                            <button disabled={saving} onClick={() => setPanel({ action: "rotation", chore })}>
                              {chore.rotationPaused ? "Resume rotation" : "Set recurrence"}
                            </button>
                          )}
                          {canCancelOccurrence && (
                            <button disabled={saving} onClick={() => {
                              if (window.confirm(`Cancel this occurrence of “${chore.name}”?`)) {
                                void mutate(`${path}/cancel`, "POST", version);
                              }
                            }}>Cancel occurrence</button>
                          )}
                          {canCancelSeries && (
                            <button disabled={saving} onClick={() => {
                              if (window.confirm(`Cancel the “${chore.name}” series and all unfinished occurrences?`)) {
                                void mutate(`/chores/${chore.id}/cancel`, "POST");
                              }
                            }}>Cancel series</button>
                          )}
                        </div>
                      </details>
                    )}
                  </div>
                  {options && panel?.chore.occurrenceId === chore.occurrenceId && (
                    <div className="planner-editor">
                      <ChoreActionForm key={panel.action} panel={panel} options={options} saving={saving}
                        dismiss={() => setPanel(undefined)} mutate={mutate} />
                    </div>
                  )}
                </li>
              );
            })}
          </ul>
        </>
      )}
    </PlannerPage>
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
