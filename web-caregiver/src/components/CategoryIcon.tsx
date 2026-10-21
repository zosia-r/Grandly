import { Activity, CalendarDays, Gift, MoreHorizontal, Pill, Stethoscope } from 'lucide-react';
import type { CategoryCode } from '../api/categories';

// Icon of a reminder category from the backend; typed on every code, so a new category has to get one here
const ICONS: Record<CategoryCode, typeof Pill> = {
  MEDICATION: Pill,
  MEASUREMENT: Activity,
  DOCTOR: Stethoscope,
  BIRTHDAY: Gift,
  EVENT: CalendarDays,
  OTHER: MoreHorizontal,
};

export const CategoryIcon = ({ code, size = 18 }: { code: CategoryCode; size?: number }) => {
  const Icon = ICONS[code];
  return <Icon size={size} />;
};
