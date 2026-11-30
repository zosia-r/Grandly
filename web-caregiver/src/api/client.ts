import { auth, logout } from "../firebase";

// Defaults to the local backend started with docker compose
const API_URL = (import.meta.env.VITE_API_URL || "http://localhost:8000").replace(/\/+$/, "");

export class ApiError extends Error {
  readonly status: number;
  // The `detail` field of a FastAPI error response, if there was one
  readonly detail: unknown;

  constructor(status: number, detail: unknown) {
    super(`API request failed with status ${status}`);
    this.name = "ApiError";
    this.status = status;
    this.detail = detail;
  }
}

// 401 detail of an irreversible action after an old sign-in; the session itself is still valid
export const RECENT_LOGIN_REQUIRED = "Recent login required";

const send = async (path: string, init: RequestInit, forceTokenRefresh: boolean): Promise<Response> => {
  const user = auth.currentUser;
  if (!user) {
    throw new ApiError(401, "Not signed in");
  }

  // Returns the cached ID token and refreshes it shortly before it expires (or now, when forced)
  const idToken = await user.getIdToken(forceTokenRefresh);

  const headers = new Headers(init.headers);
  headers.set("Authorization", `Bearer ${idToken}`);
  if (typeof init.body === "string" && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }

  return fetch(`${API_URL}${path}`, { ...init, headers });
};

// Calls a protected backend endpoint with the Firebase ID token of the signed-in user
export const apiRequest = async (path: string, init: RequestInit = {}): Promise<Response> => {
  let response = await send(path, init, false);

  // A token rejected despite being cached as valid (e.g. a clock difference): retry once with a fresh one
  if (response.status === 401) {
    response = await send(path, init, true);
  }

  if (!response.ok) {
    const body: { detail?: unknown } | null = await response.json().catch(() => null);
    const detail = body?.detail ?? null;
    if (response.status === 401 && detail !== RECENT_LOGIN_REQUIRED) {
      // The backend no longer accepts this session; ProtectedRoute then shows the login screen
      await logout().catch(() => undefined);
    }
    throw new ApiError(response.status, detail);
  }

  return response;
};

export const apiFetch = async <T>(path: string, init: RequestInit = {}): Promise<T> => {
  const response = await apiRequest(path, init);
  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
};
