import { useEffect } from "react";
import { logout } from "../firebase";
import { unsubscribeFromPush } from "../features/alerts/push-subscription";
import { isSessionIdle, markActivity } from "./session";

const ACTIVITY_EVENTS = ["pointerdown", "pointermove", "keydown", "scroll", "touchstart"] as const;
// Limits localStorage writes while the user is moving the mouse
const ACTIVITY_THROTTLE_MS = 10 * 1000;
const IDLE_CHECK_INTERVAL_MS = 30 * 1000;

// Signs the user out after IDLE_TIMEOUT_MS without any interaction in any open tab
export const useIdleLogout = (active: boolean): void => {
  useEffect(() => {
    if (!active) return;

    let lastMarked = 0;
    const handleActivity = () => {
      const now = Date.now();
      if (now - lastMarked < ACTIVITY_THROTTLE_MS) return;
      lastMarked = now;
      markActivity();
    };

    const checkIdle = () => {
      if (isSessionIdle()) {
        void unsubscribeFromPush().then(logout);
      }
    };

    // Timers are throttled in background tabs, so also check when the tab becomes visible again
    const handleVisibilityChange = () => {
      if (document.visibilityState === "visible") checkIdle();
    };

    handleActivity();
    ACTIVITY_EVENTS.forEach((event) => window.addEventListener(event, handleActivity, { passive: true }));
    document.addEventListener("visibilitychange", handleVisibilityChange);
    const interval = window.setInterval(checkIdle, IDLE_CHECK_INTERVAL_MS);

    return () => {
      ACTIVITY_EVENTS.forEach((event) => window.removeEventListener(event, handleActivity));
      document.removeEventListener("visibilitychange", handleVisibilityChange);
      window.clearInterval(interval);
    };
  }, [active]);
};
