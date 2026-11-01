import type { Senior } from './seniors-data';

// Senior edits kept only in the page's state: the backend has no endpoint for them yet.
// Applied on top of the seniors from the API until the page is refreshed.

export type SeniorEdit = Partial<Pick<Senior, 'first_name' | 'last_name' | 'wake_up_alert_time' | 'photo_url'>>;

export type SeniorLocalChanges = Record<string, SeniorEdit>;

export const NO_SENIOR_CHANGES: SeniorLocalChanges = {};

export const applySeniorChanges = (seniors: Senior[], edits: SeniorLocalChanges): Senior[] =>
  seniors.map((senior) => (edits[senior.id] ? { ...senior, ...edits[senior.id] } : senior));

// The senior after the deleted one, or the one before it when it was last
export const nextSeniorId = (seniors: Senior[], deletedId: string): string | null => {
  const index = seniors.findIndex((senior) => senior.id === deletedId);
  return (seniors[index + 1] ?? seniors[index - 1])?.id ?? null;
};
