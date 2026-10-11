
export interface ListPreview<T> {
  visible: T[];
  remainingCount: number;
}

export function getListPreview<T>(items: T[], limit: number): ListPreview<T> {
  return {
    visible: items.slice(0, limit),
    remainingCount: Math.max(0, items.length - limit),
  };
}
