import type { Senior } from './seniors-data';


export type SeniorEdit = Partial<Pick<Senior, 'photo_url'>>;

export type SeniorLocalChanges = Record<string, SeniorEdit>;

export const NO_SENIOR_CHANGES: SeniorLocalChanges = {};

export const applySeniorChanges = (seniors: Senior[], edits: SeniorLocalChanges): Senior[] =>
  seniors.map((senior) => (edits[senior.id] ? { ...senior, ...edits[senior.id] } : senior));

export const nextSeniorId = (seniors: Senior[], deletedId: string): string | null => {
  const index = seniors.findIndex((senior) => senior.id === deletedId);
  return (seniors[index + 1] ?? seniors[index - 1])?.id ?? null;
};
