import type { Order } from '../types'
import { apiFetch } from './client'

/**
 * The gift cards bought by the logged-in user (the backend filters by owner).
 * Gift cards are bought through a Stripe checkout: see api/checkouts.ts.
 */
export function fetchMyOrders(signal?: AbortSignal): Promise<Order[]> {
  return apiFetch<Order[]>('/api/orders', { signal })
}
