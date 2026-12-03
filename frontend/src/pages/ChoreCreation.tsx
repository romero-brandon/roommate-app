import { useEffect, useState, type FormEvent } from "react";
import { useNavigate, useParams } from "react-router";
import PlannerPage from "../PlannerPage";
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
    <PlannerPage title="New chore" narrow back={{ to: page, label: "Back to chores" }}>
      {error && <p role="alert" className="planner-error">{error}</p>}
      {!options && !error && <p role="status" className="planner-empty">Loading household…</p>}
      {options && !options.canManage && <p className="planner-empty">Only household owners and administrators can create chores.</p>}
      {options?.canManage && (
        <form className="planner-form" onSubmit={submit}>
          <label className="planner-field">Name<input name="name" required minLength={2} maxLength={60} /></label>
          <label className="planner-field">Description<textarea name="description" maxLength={500} /></label>
          <label className="planner-field">
            {frequency === "NONE" ? "Due date" : "First due date"} ({options.timeZone})
            <input name="dueDate" type="datetime-local" required={frequency !== "NONE"} />
          </label>
          <label className="planner-field">
            Repeats
            <select value={frequency} onChange={(event) => setFrequency(event.target.value as Frequency)}>
              {frequencies.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
            </select>
          </label>
          {frequency === "NONE" ? (
            <label className="planner-field">
              Assignee
              <select name="assignee" defaultValue="">
                <option value="">Unassigned</option>
                {options.members.map((member) => (
                  <option key={member.userId} value={member.userId}>{member.name}</option>
                ))}
              </select>
            </label>
          ) : <RotationMembers members={options.members} selected={members} onChange={setMembers} />}
          <button className="planner-primary" type="submit" disabled={saving || (frequency !== "NONE" && members.length === 0)}>
            {saving ? "Saving…" : "Save chore"}
          </button>
        </form>
      )}
    </PlannerPage>
  );
}
