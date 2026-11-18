import { useEffect, useState, type FormEvent } from "react";
import { Link, useNavigate, useParams } from "react-router";
import { request } from "../api";
import { chorePaths, frequencies, useChoreRequestKey, type ChoreOptions, type Frequency } from "../chores";
import RotationMembers from "./RotationMembers";
import "./chores.css";

export default function ChoreCreation() {
  const { householdId } = useParams();
  const { api, page } = chorePaths(householdId);
  const navigate = useNavigate();
  const [options, setOptions] = useState<ChoreOptions>();
  const [error, setError] = useState("");
  const [frequency, setFrequency] = useState<Frequency>("NONE");
  const [members, setMembers] = useState<string[]>([]);
  const [saving, setSaving] = useState(false);
  const requestKey = useChoreRequestKey();

  useEffect(() => {
    const controller = new AbortController();
    request<ChoreOptions>(`${api}/chores/options`, { signal: controller.signal })
      .then(setOptions)
      .catch((err: Error) => { if (!controller.signal.aborted) setError(err.message); });
    return () => controller.abort();
  }, [api]);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    const body = JSON.stringify({
      name: data.get("name"),
      description: data.get("description") || null,
      dueDate: data.get("dueDate") || null,
      assigneeId: data.get("assignee") || null,
      recurrence: frequency,
      rotationMemberIds: frequency === "NONE" ? null : members,
    });
    setSaving(true);
    setError("");
    try {
      await request(`${api}/chores`, {
        method: "POST",
        headers: requestKey.headerFor(api + body),
        body,
      });
      requestKey.clear();
      navigate(page);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not create the chore.");
    } finally {
      setSaving(false);
    }
  }

  return (
    <main className="chore-page">
      <Link to={page}>Back to chores</Link>
      <h1>New chore</h1>
      {error && <p role="alert">{error}</p>}
      {!options && !error && <p role="status">Loading household…</p>}
      {options && !options.canManage && <p>Only household owners and administrators can create chores.</p>}
      {options?.canManage && (
        <form className="chore-form" onSubmit={submit}>
          <label>Name<input name="name" required minLength={2} maxLength={60} /></label>
          <label>Description<textarea name="description" maxLength={500} /></label>
          <label>
            {frequency === "NONE" ? "Due date" : "First due date"} ({options.timeZone})
            <input name="dueDate" type="datetime-local" required={frequency !== "NONE"} />
          </label>
          <label>
            Repeats
            <select value={frequency} onChange={(event) => setFrequency(event.target.value as Frequency)}>
              {frequencies.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
            </select>
          </label>
          {frequency === "NONE" ? (
            <label>
              Assignee
              <select name="assignee" defaultValue="">
                <option value="">Unassigned</option>
                {options.members.map((member) => (
                  <option key={member.userId} value={member.userId}>{member.name}</option>
                ))}
              </select>
            </label>
          ) : <RotationMembers members={options.members} selected={members} onChange={setMembers} />}
          <button type="submit" disabled={saving || (frequency !== "NONE" && members.length === 0)}>
            {saving ? "Saving…" : "Save chore"}
          </button>
        </form>
      )}
    </main>
  );
}
