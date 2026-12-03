import { useState, type SubmitEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import PlannerPage from '../PlannerPage'
import { useAuth } from '../auth'

export default function LoginPage() {
  const { login } = useAuth()
  const navigate = useNavigate()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  async function handleSubmit(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    setError(null)
    setSubmitting(true)
    try {
      await login(email, password)
      navigate('/home')
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Login failed')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <PlannerPage title="Log in" context="Roommate" narrow>
      <form onSubmit={handleSubmit} className="planner-form">
        <label className="planner-field">
          Email
          <input type="email" autoComplete="email" value={email} onChange={e => setEmail(e.target.value)} required />
        </label>
        <label className="planner-field">
          Password
          <input type="password" autoComplete="current-password" value={password} onChange={e => setPassword(e.target.value)} required />
        </label>
        {error && <p role="alert" className="planner-error">{error}</p>}
        <button className="planner-primary" type="submit" disabled={submitting}>{submitting ? 'Logging in…' : 'Log in'}</button>
      </form>
      <p className="planner-form-footer">No account? <Link to="/register">Register</Link></p>
    </PlannerPage>
  )
}
