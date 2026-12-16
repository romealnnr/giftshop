import type { CheckoutStarted, CheckoutStatusResponse } from '../types'
import { apiFetch } from './client'

/**
 * Starts a purchase. The same idempotency key always returns the same Stripe
 * payment page: a double click or a retry never creates two payments.
 */
export function startCheckout(giftCardId: number, idempotencyKey: string): Promise<CheckoutStarted> {
  return apiFetch<CheckoutStarted>('/api/checkouts', {
    method: 'POST',
    headers: { 'Idempotency-Key': idempotencyKey },
    body: JSON.stringify({ giftCardId }),
  })
}

/** Polled by the success page until the webhook has created the gift card. */
export function fetchCheckoutStatus(checkoutId: string, signal?: AbortSignal): Promise<CheckoutStatusResponse> {
  return apiFetch<CheckoutStatusResponse>(`/api/checkouts/${encodeURIComponent(checkoutId)}`, { signal })
}
