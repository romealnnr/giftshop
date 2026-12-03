import { apiFetch } from './client'

const EXPORT_FILE_NAME = 'giftshop-my-data.json'

/**
 * GDPR right of access and portability (art. 15 and 20): downloads all the user's data.
 *
 * A plain <a href="/api/me/data"> link cannot work: the request needs the access token
 * in the Authorization header. So the JSON is fetched, turned into an in-memory file
 * (a Blob) and saved through a temporary link.
 */
export async function downloadMyData(): Promise<void> {
  const data = await apiFetch<unknown>('/api/me/data')
  const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' })
  const url = URL.createObjectURL(blob)

  const link = document.createElement('a')
  link.href = url
  link.download = EXPORT_FILE_NAME
  document.body.append(link)
  link.click()
  link.remove()

  // Free the memory once the browser has started the download
  setTimeout(() => URL.revokeObjectURL(url), 0)
}

/** GDPR right to erasure (art. 17): the backend checks the password before deleting. */
export function deleteAccount(password: string): Promise<void> {
  return apiFetch<void>('/api/me', {
    method: 'DELETE',
    body: JSON.stringify({ password }),
  })
}
