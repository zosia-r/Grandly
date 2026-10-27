import type { Senior } from './seniors-data';

// Senior edits and deletions kept only in the page's state: the backend has no endpoints for them yet.
// Applied on top of the seniors from the API until the page is refreshed.

export type SeniorEdit = Partial<Pick<Senior, 'first_name' | 'last_name' | 'wake_up_alert_time' | 'photo_url'>>;

export interface SeniorLocalChanges {
  edits: Record<string, SeniorEdit>;
  deletedIds: string[];
}

export const NO_SENIOR_CHANGES: SeniorLocalChanges = { edits: {}, deletedIds: [] };

export const applySeniorChanges = (seniors: Senior[], changes: SeniorLocalChanges): Senior[] =>
  seniors
    .filter((senior) => !changes.deletedIds.includes(senior.id))
    .map((senior) => (changes.edits[senior.id] ? { ...senior, ...changes.edits[senior.id] } : senior));

// The senior after the deleted one, or the one before it when it was last
export const nextSeniorId = (seniors: Senior[], deletedId: string): string | null => {
  const index = seniors.findIndex((senior) => senior.id === deletedId);
  return (seniors[index + 1] ?? seniors[index - 1])?.id ?? null;
};
