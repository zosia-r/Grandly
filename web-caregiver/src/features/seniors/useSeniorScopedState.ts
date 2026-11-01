import { useCallback, useMemo, useState, type SetStateAction } from 'react';
import { useSeniors } from './seniors-context';

export const useSeniorScopedState = <T>(
  initial: () => T,
): [T, (action: SetStateAction<T>) => void, (id: string, action: SetStateAction<T>) => void] => {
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

  const setValueFor = useCallback(
    (id: string, action: SetStateAction<T>) => {
      setBySenior((current) => {
        const previous = id in current ? current[id] : initialValue;
        const next = typeof action === 'function' ? (action as (prev: T) => T)(previous) : action;
        return { ...current, [id]: next };
      });
    },
    [initialValue],
  );

  const setValue = useCallback(
    (action: SetStateAction<T>) => {
      if (seniorId) setValueFor(seniorId, action);
    },
    [seniorId, setValueFor],
  );

  return [value, setValue, setValueFor];
};
