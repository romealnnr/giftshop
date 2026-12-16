import { Link } from 'react-router'

/** Stripe sends the buyer here when they leave the payment page without paying. */
export function CheckoutCancelPage() {
  return (
    <div className="page-intro">
      <h1>Paiement annulé</h1>
      <p>Aucun montant n’a été débité, et aucune carte n’a été créée.</p>
      <p>
        <Link to="/">Retour au catalogue</Link>
      </p>
    </div>
  )
}
