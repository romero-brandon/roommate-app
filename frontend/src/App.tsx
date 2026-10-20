import { useEffect, useState } from 'react'
import { request } from './api'

type Health = { status: string; users: number }

export default function App() {
  const [health, setHealth] = useState<Health | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    request<Health>('/health')
      .then(setHealth)
      .catch(e => setError(e.message))
  }, [])

  return (
    <main style={{ padding: 24, fontFamily: 'sans-serif' }}>
      <h1>Roommate App</h1>
      {error && <p style={{ color: 'red' }}>Backend error: {error}</p>}
      {health && <p>Backend: {health.status}. Users in DB: {health.users}</p>}
      {!health && !error && <p>Loading…</p>}
    </main>
  )
}