import { useRef } from "react";

export const frequencies = [
  ["NONE", "Does not repeat"],
  ["DAILY", "Daily"],
  ["WEEKLY", "Weekly"],
  ["BIWEEKLY", "Every two weeks"],
  ["MONTHLY", "Monthly"],
] as const;

export type Frequency = typeof frequencies[number][0];
export type Member = { userId: string; name: string };
export type ChoreOptions = { timeZone: string; canManage: boolean; members: Member[] };

export type Occurrence = {
  id: string;
  occurrenceId: string;
  name: string;
  description: string | null;
  dueDate: string | null;
  assigneeId: string | null;
  assigneeName: string | null;
  creatorId: string | null;
  completedAt: string | null;
  status: "OPEN" | "OVERDUE" | "UNASSIGNED" | "COMPLETED" | "CANCELED";
  version: number;
  recurrence: Frequency;
  rotationPaused: boolean;
  seriesCanceled: boolean;
  undoAvailable: boolean;
};

export type HistoryItem = {
  id: string;
  kind: "COMPLETE" | "UNDO";
  choreName: string;
  actorName: string | null;
  assigneeName: string | null;
  occurredAt: string;
  undone: boolean;
  canceled: boolean;
};

export function chorePaths(householdId?: string) {
  return {
    api: `/households/${householdId ?? "current"}`,
    page: householdId ? `/household/${householdId}/chores` : "/chores",
  };
}

export function useChoreRequestKey() {
  const pending = useRef<{ signature: string; key: string } | undefined>(undefined);
  return {
    headerFor(signature: string) {
      if (pending.current?.signature !== signature) {
        const key = globalThis.crypto?.randomUUID?.();
        if (!key) return undefined;
        pending.current = { signature, key };
      }
      return { "Idempotency-Key": pending.current.key };
    },
    clear() {
      pending.current = undefined;
    },
  };
}

export function localDateTime(value: string | null, timeZone: string) {
  if (!value) return "";
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone, year: "numeric", month: "2-digit", day: "2-digit",
    hour: "2-digit", minute: "2-digit", hourCycle: "h23",
  }).formatToParts(new Date(value));
  const part = (type: string) => parts.find((piece) => piece.type === type)?.value;
  return `${part("year")}-${part("month")}-${part("day")}T${part("hour")}:${part("minute")}`;
}

export function displayTime(value: string, timeZone: string) {
  return new Intl.DateTimeFormat(undefined, { timeZone, dateStyle: "medium", timeStyle: "short" })
    .format(new Date(value));
}
