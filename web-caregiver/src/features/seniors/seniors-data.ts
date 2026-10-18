// ============================================================
// MOCK DATA
// ============================================================

export interface Senior {
  id: string;
  first_name: string;
  last_name: string;
}

export const MOCK_SENIORS: Senior[] = [
  { id: 'senior-1', first_name: 'Jan', last_name: 'Kowalski' },
  { id: 'senior-2', first_name: 'Anna', last_name: 'Nowak' },
  { id: 'senior-3', first_name: 'Stanisław', last_name: 'Wokulski' },
];

export const getSeniorFullName = (senior: Senior): string =>
  `${senior.first_name} ${senior.last_name}`;

export const getSeniorInitials = (senior: Senior): string =>
  `${senior.first_name[0] ?? ''}${senior.last_name[0] ?? ''}`.toUpperCase();
