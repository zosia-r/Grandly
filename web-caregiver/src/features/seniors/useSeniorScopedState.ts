import { useCallback, useMemo, useState, type SetStateAction } from 'react';
import { useSeniors } from './seniors-context';

export const useSeniorScopedState = <T>(initial: () => T): [T, (action: SetStateAction<T>) => void] => {
  const { seniors, selectedSenior } = useSeniors();
  const [bySenior, setBySenior] = useState<Record<string, T>>({});
  const [initialValue] = useState(initial);
  const seniorId = selectedSenior?.id ?? null;

  const liveIds = useMemo(() => new Set(seniors.map((senior) => senior.id)), [seniors]);
  const hasStale = Object.keys(bySenior).some((id) => !liveIds.has(id));
  if (hasStale) {
    setBySenior(Object.fromEntries(Object.entries(bySenior).filter(([id]) => liveIds.has(id))));
  }

  const value = seniorId && seniorId in bySenior ? bySenior[seniorId] : initialValue;

  const setValue = useCallback(
    (action: SetStateAction<T>) => {
      if (!seniorId) return;
      setBySenior((current) => {
        const previous = seniorId in current ? current[seniorId] : initialValue;
        const next = typeof action === 'function' ? (action as (prev: T) => T)(previous) : action;
        return { ...current, [seniorId]: next };
      });
    },
    [seniorId, initialValue],
  );

  return [value, setValue];
};
