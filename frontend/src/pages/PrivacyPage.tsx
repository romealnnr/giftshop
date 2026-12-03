import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { ApiError } from '../api/client'
import { deleteAccount, downloadMyData } from '../api/privacy'
import { useAuth } from '../auth/useAuth'

export function PrivacyPage() {
  const { user, logout } = useAuth()
  const navigate = useNavigate()

  const [downloading, setDownloading] = useState(false)
  const [downloadError, setDownloadError] = useState<string | null>(null)

  const [deleteFormOpen, setDeleteFormOpen] = useState(false)
  const [password, setPassword] = useState('')
  const [understood, setUnderstood] = useState(false)
  const [deleting, setDeleting] = useState(false)
  const [deleteError, setDeleteError] = useState<string | null>(null)

  async function handleDownload() {
    setDownloadError(null)
    setDownloading(true)
    try {
      await downloadMyData()
    } catch {
      setDownloadError("Le téléchargement a échoué. Réessaie plus tard.")
    } finally {
      setDownloading(false)
    }
  }

  async function handleDelete(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setDeleteError(null)
    setDeleting(true)
    try {
      await deleteAccount(password)
    } catch (e) {
      setDeleteError(
        e instanceof ApiError && e.status === 403
          ? 'Mot de passe incorrect. Ton compte n’a pas été supprimé.'
          : 'La suppression a échoué. Ton compte n’a pas été supprimé.',
      )
      setDeleting(false)
      return
    }

    // The account no longer exists: leave the protected page first, then clear the
    // session in the browser (access token in memory and refresh cookie)
    navigate('/account-deleted', { replace: true })
    void logout()
  }

  function closeDeleteForm() {
    setDeleteFormOpen(false)
    setPassword('')
    setUnderstood(false)
    setDeleteError(null)
  }

  return (
    <>
      <div className="page-intro">
        <h1>Mes données</h1>
        <p>
          Compte : <strong>{user?.email}</strong>
        </p>
      </div>

      <section className="privacy-section">
        <h2>Télécharger mes données</h2>
        <p>
          Un fichier JSON avec ton profil, tes cartes achetées et l’historique de leurs
          utilisations. Il contient tes <strong>codes de cartes</strong> : conserve-le en lieu
          sûr, ou supprime-le après l’avoir consulté.
        </p>
        <button type="button" className="button" onClick={handleDownload} disabled={downloading}>
          {downloading ? 'Préparation…' : 'Télécharger mes données'}
        </button>
        {downloadError && (
          <p className="form__error" role="alert">
            {downloadError}
          </p>
        )}
      </section>

      <section className="privacy-section danger-zone">
        <h2>Supprimer mon compte</h2>
        <p>Cette action est définitive et ne peut pas être annulée.</p>
        <ul>
          <li>Ton adresse e-mail et ton mot de passe sont effacés.</li>
          <li>Tu ne pourras plus voir tes cartes : télécharge tes données avant, si besoin.</li>
          <li>
            Les traces comptables de tes achats sont conservées, comme la loi l’impose, mais elles
            ne sont plus rattachées à toi.
          </li>
        </ul>

        {!deleteFormOpen ? (
          <button
            type="button"
            className="button button--danger-outline"
            onClick={() => setDeleteFormOpen(true)}
          >
            Supprimer mon compte…
          </button>
        ) : (
          <form className="form form--left" onSubmit={handleDelete}>
            <label className="form__field">
              Confirme avec ton mot de passe
              <input
                type="password"
                autoComplete="current-password"
                required
                value={password}
                onChange={(e) => setPassword(e.target.value)}
              />
            </label>

            <label className="form__checkbox">
              <input
                type="checkbox"
                checked={understood}
                onChange={(e) => setUnderstood(e.target.checked)}
              />
              Je comprends que la suppression de mon compte est définitive.
            </label>

            {deleteError && (
              <p className="form__error" role="alert">
                {deleteError}
              </p>
            )}

            <div className="form__actions">
              <button
                type="submit"
                className="button button--danger"
                disabled={!understood || password === '' || deleting}
              >
                {deleting ? 'Suppression…' : 'Supprimer définitivement mon compte'}
              </button>
              <button type="button" className="button button--secondary" onClick={closeDeleteForm}>
                Annuler
              </button>
            </div>
          </form>
        )}
      </section>
    </>
  )
}
