import { useRef, useState } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { ApiError } from '../api/client'
import { startCheckout } from '../api/checkouts'
import { useAuth } from '../auth/useAuth'

/** Only Stripe's own payment pages: never redirect to an address we did not expect. */
const STRIPE_CHECKOUT_PREFIX = 'https://checkout.stripe.com/'

export function BuyButton({ giftCardId }: { giftCardId: number }) {
  const { status } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [redirecting, setRedirecting] = useState(false)
  const [error, setError] = useState<string | null>(null)

  // One key per purchase intent, kept across retries: if the first call fails
  // after Stripe created the session, the retry gets the same payment page
  const idempotencyKey = useRef<string | null>(null)

  async function handleClick() {
    if (status !== 'authenticated') {
      navigate('/login', { state: { from: location.pathname } })
      return
    }

    idempotencyKey.current ??= crypto.randomUUID()
    setError(null)
    setRedirecting(true)
    try {
      const { checkoutUrl } = await startCheckout(giftCardId, idempotencyKey.current)
      if (!checkoutUrl.startsWith(STRIPE_CHECKOUT_PREFIX)) {
        throw new Error('Unexpected payment page address')
      }
      // A full navigation: the payment page belongs to Stripe, not to our app
      window.location.assign(checkoutUrl)
    } catch (e) {
      if (e instanceof ApiError && (e.status === 409 || e.status === 422)) {
        // This purchase is over (or the key is unusable): the next click starts a new one
        idempotencyKey.current = null
      }
      setError(e instanceof ApiError && e.status === 429
        ? 'Trop de tentatives. Réessaie dans une minute.'
        : 'Le paiement n’a pas pu démarrer. Réessaie.')
      setRedirecting(false)
    }
  }

  return (
    <>
      <button
        type="button"
        className="button"
        onClick={handleClick}
        disabled={redirecting || status === 'loading'}
      >
        {redirecting ? 'Redirection vers le paiement…' : 'Acheter'}
      </button>
      {error && (
        <p className="form__error" role="alert">
          {error}
        </p>
      )}
    </>
  )
}
