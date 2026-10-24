import type { Occurrence } from '../../api/reminders';

// Single occurrences removed in the calendar, kept only in the page's state: the backend has no endpoint
// for cancelling one occurrence yet. Applied on top of the occurrences from the API until the page is refreshed.

export interface OccurrenceRemoval {
  reminderId: string;
  originalScheduledAt: string;
}

export const applyRemovals = (occurrences: Occurrence[], removals: OccurrenceRemoval[]): Occurrence[] =>
  removals.length === 0
    ? occurrences
    : occurrences.filter(
        (o) =>
          !removals.some(
            (r) =>
              r.reminderId === o.reminder_id && Date.parse(r.originalScheduledAt) === Date.parse(o.original_scheduled_at)
          )
      );
