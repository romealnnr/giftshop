import { Link } from 'react-router'

export function AccountDeletedPage() {
  return (
    <div className="page-intro">
      <h1>Ton compte a été supprimé</h1>
      <p>
        Tes données personnelles ont été effacées. Les traces comptables de tes achats sont
        conservées de façon anonyme, comme la loi l’impose.
      </p>
      <p>
        <Link to="/">Retour au catalogue</Link>
      </p>
    </div>
  )
}
