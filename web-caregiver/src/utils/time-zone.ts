// Date helpers for a given IANA time zone (in the panel: the senior's). Date keys are 'YYYY-MM-DD'
// calendar dates in that zone.

// Offset of a time zone from UTC, in minutes, at the given instant
const getOffsetMinutes = (instant: Date, timeZone: string): number => {
  const parts = new Intl.DateTimeFormat("en-US", {
    timeZone,
    hourCycle: "h23",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit",
  }).formatToParts(instant);

  const get = (type: string) => Number(parts.find((p) => p.type === type)?.value);
  const asUtc = Date.UTC(get("year"), get("month") - 1, get("day"), get("hour"), get("minute"), get("second"));
  const truncated = Math.floor(instant.getTime() / 1000) * 1000;
  return Math.round((asUtc - truncated) / 60000);
};

// ISO datetime (UTC, with "Z") of a wall-clock time in the given zone, e.g. 00:00 of a date key
export const zonedDateTimeToIso = (dateKey: string, time: string, timeZone: string): string => {
  const [y, m, d] = dateKey.split("-").map(Number);
  const [hh, mm] = time.split(":").map(Number);
  const wallClock = Date.UTC(y, m - 1, d, hh, mm);
  // Two passes so that a time right next to a DST change still gets the right offset
  const firstGuess = wallClock - getOffsetMinutes(new Date(wallClock), timeZone) * 60000;
  const utc = wallClock - getOffsetMinutes(new Date(firstGuess), timeZone) * 60000;
  return new Date(utc).toISOString();
};

// Date key (in the given zone) of an ISO datetime
export const dateKeyInZone = (iso: string, timeZone: string): string =>
  new Intl.DateTimeFormat("en-CA", { timeZone, year: "numeric", month: "2-digit", day: "2-digit" }).format(new Date(iso));

// Time 'HH:mm' of an ISO datetime in the given zone
export const timeInZone = (iso: string, timeZone: string): string =>
  new Intl.DateTimeFormat("en-GB", { timeZone, hour: "2-digit", minute: "2-digit", hourCycle: "h23" }).format(new Date(iso));

// Adds days to a date key; works on calendar dates only, so no time zone is involved
export const addDaysToKey = (dateKey: string, days: number): string => {
  const [y, m, d] = dateKey.split("-").map(Number);
  const date = new Date(Date.UTC(y, m - 1, d + days));
  return date.toISOString().slice(0, 10);
};

// Date key of "now" in the given zone
export const todayKeyInZone = (timeZone: string): string => dateKeyInZone(new Date().toISOString(), timeZone);
