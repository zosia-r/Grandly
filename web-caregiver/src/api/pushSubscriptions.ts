import { apiFetch } from "./client";

// Stores the browser's push subscription for the signed-in caregiver (idempotent: sent again on every login)
export const savePushSubscription = (subscription: PushSubscription): Promise<void> =>
  apiFetch<void>("/api/v1/push-subscriptions/", {
    method: "POST",
    body: JSON.stringify(subscription),
  });
