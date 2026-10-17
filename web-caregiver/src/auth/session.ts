// Caregivers work with health data, so a session ends after a period of inactivity
export const IDLE_TIMEOUT_MS = 30 * 60 * 1000;

const STORAGE_KEY = "grandly:lastActivity";

// Fallback for browsers where localStorage is unavailable (e.g. blocked site data)
let lastActivityInMemory = 0;

const readLastActivity = (): number => {
  try {
    const stored = Number(localStorage.getItem(STORAGE_KEY));
    if (stored > 0) return stored;
  } catch {
    // ignore, use the in-memory value
  }
  return lastActivityInMemory;
};

// Stored in localStorage so all open tabs share one activity clock
export const markActivity = (): void => {
  lastActivityInMemory = Date.now();
  try {
    localStorage.setItem(STORAGE_KEY, String(lastActivityInMemory));
  } catch {
    // ignore, the in-memory value is enough for this tab
  }
};

export const clearActivity = (): void => {
  lastActivityInMemory = 0;
  try {
    localStorage.removeItem(STORAGE_KEY);
  } catch {
    // ignore
  }
};

export const isSessionIdle = (): boolean => {
  const lastActivity = readLastActivity();
  return lastActivity > 0 && Date.now() - lastActivity > IDLE_TIMEOUT_MS;
};

const CAREGIVER_ID_KEY = "grandly:caregiverId";

// Remembers which caregiver record belongs to the Firebase user, so a page refresh
// can read it by id without registering again
export const storeCaregiverId = (uid: string, caregiverId: string): void => {
  try {
    localStorage.setItem(CAREGIVER_ID_KEY, JSON.stringify({ uid, caregiverId }));
  } catch {
    // ignore, the caregiver is registered again after a refresh
  }
};

export const readCaregiverId = (uid: string): string | null => {
  try {
    const stored = JSON.parse(localStorage.getItem(CAREGIVER_ID_KEY) ?? "null") as {
      uid?: string;
      caregiverId?: string;
    } | null;
    return stored?.uid === uid && stored.caregiverId ? stored.caregiverId : null;
  } catch {
    return null;
  }
};

export const clearCaregiverId = (): void => {
  try {
    localStorage.removeItem(CAREGIVER_ID_KEY);
  } catch {
    // ignore
  }
};
