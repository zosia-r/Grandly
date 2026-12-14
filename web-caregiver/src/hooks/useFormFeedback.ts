// The behaviour of an invalid form, the same in every form (see components/form-feedback)
import { useCallback, useEffect, useRef, useState } from 'react';

// Keyframes in index.css; the key of the button (the number of rejected submits) restarts it
export const shakeClass = 'animate-[form-shake_400ms_ease-in-out] motion-reduce:animate-none';

export const hasErrors = (errors: object): boolean => Object.values(errors).some(Boolean);

// Counts the rejected submits of a form (failed validation)
export const useInvalidSubmit = () => {
  const [invalidAttempts, setInvalidAttempts] = useState(0);
  const reportInvalid = useCallback(() => setInvalidAttempts((n) => n + 1), []);
  return { invalidAttempts, reportInvalid };
};

// After each rejected submit, moves the focus to the first invalid field of the form
export const useFocusOnInvalid = (invalidAttempts: number) => {
  const formRef = useRef<HTMLFormElement>(null);
  useEffect(() => {
    if (invalidAttempts === 0) return;
    const firstInvalid = formRef.current?.querySelector<HTMLElement>('[aria-invalid="true"]');
    firstInvalid?.scrollIntoView?.({ behavior: 'smooth', block: 'center' });
    firstInvalid?.focus({ preventScroll: true });
  }, [invalidAttempts]);
  return { formRef };
};
