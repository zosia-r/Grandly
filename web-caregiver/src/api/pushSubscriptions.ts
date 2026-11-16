import { apiFetch } from "./client";

export const savePushSubscription = (subscription: PushSubscription): Promise<void> =>
  apiFetch<void>("/api/v1/push-subscriptions/", {
    method: "POST",
    body: JSON.stringify(subscription),
  });

export const deletePushSubscription = (endpoint: string): Promise<void> =>
  apiFetch<void>("/api/v1/push-subscriptions/", {
    method: "DELETE",
    body: JSON.stringify({ endpoint }),
  });
