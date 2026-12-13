import { Activity, CalendarDays, Gift, MoreHorizontal, Pill, Stethoscope } from 'lucide-react';

// The reminder category codes of the backend (CategoryCode in api/categories), repeated here so that
// the shared components do not depend on the API layer. A code missing here fails to type-check
// where CategoryIcon is used, so a new category still has to get an icon.
export type CategoryIconCode = 'MEDICATION' | 'MEASUREMENT' | 'DOCTOR' | 'BIRTHDAY' | 'EVENT' | 'OTHER';

const ICONS: Record<CategoryIconCode, typeof Pill> = {
  MEDICATION: Pill,
  MEASUREMENT: Activity,
  DOCTOR: Stethoscope,
  BIRTHDAY: Gift,
  EVENT: CalendarDays,
  OTHER: MoreHorizontal,
};

export const CategoryIcon = ({ code, size = 18 }: { code: CategoryIconCode; size?: number }) => {
  const Icon = ICONS[code];
  return <Icon size={size} />;
};
