import { useState, type SubmitEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import PlannerPage from '../PlannerPage'
import { useAuth } from '../auth'
import { request } from '../api'

export default function RegisterPage() {
  const { login } = useAuth()
  const navigate = useNavigate()
  const [username, setUsername] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [confirm, setConfirm] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  async function handleSubmit(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    setError(null)

    if (password !== confirm) {
      setError('Passwords do not match')
      return
    }

    setSubmitting(true)
    try {
      await request('/auth/register', {
        method: 'POST',
        body: JSON.stringify({ username, email, password }),
      })

      await login(email, password)
      navigate('/home')
    } catch (err) {
      if (err instanceof Error) {
        setError(err.message)
      } else {
        setError('Registration failed')
      }
    } finally {
      setSubmitting(false)
    }
  }

  let buttonLabel = 'Create account'
  if (submitting) {
    buttonLabel = 'Creating account…'
  }

  return (
    <PlannerPage title="Create account" context="Roommate" narrow>
      <form onSubmit={handleSubmit} className="planner-form">
        <label className="planner-field">
          Username
          <input type="text" autoComplete="username" value={username} onChange={e => setUsername(e.target.value)} required />
        </label>
        <label className="planner-field">
          Email
          <input type="email" autoComplete="email" value={email} onChange={e => setEmail(e.target.value)} required />
        </label>
        <label className="planner-field">
          Password
          <input type="password" autoComplete="new-password" value={password} onChange={e => setPassword(e.target.value)} required />
        </label>
        <label className="planner-field">
          Confirm password
          <input type="password" autoComplete="new-password" value={confirm} onChange={e => setConfirm(e.target.value)} required />
        </label>
        {error && <p role="alert" className="planner-error">{error}</p>}
        <button className="planner-primary" type="submit" disabled={submitting}>{buttonLabel}</button>
      </form>
      <p className="planner-form-footer">Already have an account? <Link to="/login">Log in</Link></p>
    </PlannerPage>
  )
}
