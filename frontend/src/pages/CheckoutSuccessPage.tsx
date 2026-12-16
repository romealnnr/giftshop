import { useEffect, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router'
import { fetchCheckoutStatus } from '../api/checkouts'

const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
const POLL_INTERVAL_MS = 1500
const MAX_WAIT_MS = 60_000

type Outcome = 'waiting' | 'expired' | 'slow' | 'invalid'

function sleep(ms: number, signal: AbortSignal): Promise<void> {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(resolve, ms)
    signal.addEventListener('abort', () => {
      clearTimeout(timer)
      reject(signal.reason)
    })
  })
}

/**
 * Stripe sends the buyer here after paying. This page proves nothing and creates
 * nothing: it waits until the signed webhook has created the gift card, by
 * polling the checkout status, then shows the card in "My cards".
 */
export function CheckoutSuccessPage() {
  const [searchParams] = useSearchParams()
  const navigate = useNavigate()
  const checkoutId = searchParams.get('checkout_id') ?? ''
  const isValidId = UUID_PATTERN.test(checkoutId)
  const [outcome, setOutcome] = useState<Outcome>('waiting')

  useEffect(() => {
    if (!isValidId) return
    const controller = new AbortController()

    async function poll() {
      const deadline = Date.now() + MAX_WAIT_MS
      while (Date.now() < deadline) {
        try {
          const checkout = await fetchCheckoutStatus(checkoutId, controller.signal)
          if (checkout.status === 'COMPLETED' && checkout.orderId) {
            navigate('/my-cards', { replace: true, state: { purchasedOrderId: checkout.orderId } })
            return
          }
          if (checkout.status === 'EXPIRED') {
            setOutcome('expired')
            return
          }
        } catch {
          if (controller.signal.aborted) return
          // A network hiccup: keep polling until the deadline
        }
        await sleep(POLL_INTERVAL_MS, controller.signal)
      }
      setOutcome('slow')
    }

    poll().catch(() => {
      // Aborted when leaving the page: nothing to do
    })
    return () => controller.abort()
  }, [checkoutId, isValidId, navigate])

  const shown: Outcome = isValidId ? outcome : 'invalid'

  return (
    <div className="page-intro">
      {shown === 'waiting' && (
        <>
          <h1>Paiement reçu</h1>
          <p role="status">Nous préparons ta carte cadeau, cela ne prend que quelques secondes…</p>
        </>
      )}
      {shown === 'slow' && (
        <>
          <h1>Confirmation en cours</h1>
          <p role="status">
            La confirmation du paiement prend plus de temps que prévu. Ta carte apparaîtra dans{' '}
            <Link to="/my-cards">Mes cartes</Link> dès qu’elle sera prête.
          </p>
        </>
      )}
      {shown === 'expired' && (
        <>
          <h1>Paiement non abouti</h1>
          <p role="alert">
            Ce paiement a expiré sans être finalisé. Aucune carte n’a été créée.{' '}
            <Link to="/">Retour au catalogue</Link>
          </p>
        </>
      )}
      {shown === 'invalid' && (
        <>
          <h1>Lien invalide</h1>
          <p>
            <Link to="/">Retour au catalogue</Link>
          </p>
        </>
      )}
    </div>
  )
}
