import { useEffect, useEffectEvent, useState, type FormEvent } from 'react'
import { adminDeleteLearner, adminGetLearner, adminListLearners, adminSaveLearner } from '../api'
import { formatDate } from '../lib/format'
import type { Learner, LearnerOption } from '../types'
import { Icon } from './Icons'

interface Props {
  adminKey: string
  busy: boolean
  run: (action: () => Promise<void>, message?: string) => Promise<void>
  onError: (error: unknown) => void
  onChange: (id: number, learner: LearnerOption | null) => void
}

export default function LearnerAdmin({ adminKey, busy, run, onError, onChange }: Props) {
  const [list, setList] = useState<Learner[] | null>(null)
  const [failed, setFailed] = useState(false)
  const [attempt, setAttempt] = useState(0)
  const [editing, setEditing] = useState<number | null>(null)
  const [confirm, setConfirm] = useState<number | null>(null)
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [validation, setValidation] = useState('')
  const reportError = useEffectEvent(onError)

  useEffect(() => {
    let cancelled = false
    adminListLearners(adminKey)
      .then((rows) => {
        if (!cancelled) setList(rows)
      })
      .catch((error: unknown) => {
        if (cancelled) return
        setFailed(true)
        reportError(error)
      })
    return () => { cancelled = true }
  }, [adminKey, attempt])

  function fill(learner: Learner | null) {
    setEditing(learner?.id ?? null)
    setName(learner?.name ?? '')
    setEmail(learner?.email ?? '')
    setValidation('')
    setConfirm(null)
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    if (busy || !list) return
    if (!name.trim()) return setValidation('Enter a learner name.')
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      return setValidation('Enter a valid email address.')
    }
    setValidation('')
    void run(async () => {
      const saved = await adminSaveLearner(adminKey, editing, { name, email })
      setList([...list.filter((item) => item.id !== saved.id), saved]
        .sort((a, b) => a.name.localeCompare(b.name) || a.id - b.id))
      onChange(saved.id, { id: saved.id, name: saved.name })
      fill(null)
    }, editing === null ? 'Learner added.' : 'Learner updated.')
  }

  function remove(id: number) {
    if (confirm !== id || busy) return
    void run(async () => {
      await adminDeleteLearner(adminKey, id)
      setList((rows) => rows && rows.filter((item) => item.id !== id))
      if (editing === id) fill(null)
      setConfirm(null)
      onChange(id, null)
    }, 'Learner, progress and linked chats deleted.')
  }

  if (failed) {
    return (
      <button className="btn" onClick={() => {
        setFailed(false)
        setAttempt((value) => value + 1)
      }}>Retry loading learners</button>
    )
  }
  if (!list) return <p className="muted" role="status">Loading learners…</p>

  return (
    <div className="admin__grid">
      <form className="card" onSubmit={submit} noValidate autoComplete="off">
        <h2>{editing === null ? 'New learner' : 'Edit learner'}</h2>
        <p className="muted learner-hint">
          Use synthetic details only. Names are public in the learner selector. Emails are for administrators.
        </p>
        <div className="field">
          <label htmlFor="learner-name">Name</label>
          <input className="input" id="learner-name" required maxLength={255} disabled={busy}
            value={name} onChange={(event) => setName(event.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="learner-email">Email</label>
          <input className="input" id="learner-email" type="email" required maxLength={254} disabled={busy}
            placeholder="demo@example.test" value={email} onChange={(event) => setEmail(event.target.value)} />
        </div>
        {validation && <p className="notice notice--error learner-hint" role="alert">{validation}</p>}
        <div className="form-row">
          <button className="btn btn--primary" type="submit" disabled={busy}>
            {editing === null ? 'Add learner' : 'Save changes'}
          </button>
          {editing !== null && (
            <button className="btn" type="button" disabled={busy} onClick={() => fill(null)}>Cancel</button>
          )}
        </div>
      </form>
      <section className="card" aria-labelledby="learner-list">
        <h2 id="learner-list">Learners ({list.length})</h2>
        {!list.length && <p className="muted">No learners yet. Add a synthetic learner to begin.</p>}
        <ul>
          {list.map((item) => (
            <li key={item.id} className="course-row" data-selected={editing === item.id}>
              <div className="course-row__main">
                <div className="learner-details">
                  <strong>{item.name}</strong> <span className="muted">#{item.id}</span>
                  <p>{item.email}</p>
                  <p className="material__meta">Created {formatDate(item.createdAt)}</p>
                </div>
                <div className="row-actions">
                  <button type="button" className="icon-btn" aria-label={`Edit learner ${item.name}`} disabled={busy}
                    onClick={() => void run(async () => {
                      fill(await adminGetLearner(adminKey, item.id))
                      document.getElementById('learner-name')?.scrollIntoView({ block: 'center' })
                    })}>
                    <Icon name="edit" />
                  </button>
                  <button type="button" className="icon-btn" aria-label={`Delete learner ${item.name}`} disabled={busy}
                    onClick={() => setConfirm(item.id)}>
                    <Icon name="trash" />
                  </button>
                </div>
              </div>
              {confirm === item.id && (
                <div className="confirm learner-details" role="alert">
                  <p>Delete {item.name}, their progress and all their linked chats? This cannot be undone.</p>
                  <button type="button" className="btn btn--danger" disabled={busy}
                    onClick={() => remove(item.id)}>Delete learner</button>
                  <button type="button" className="btn" disabled={busy} onClick={() => setConfirm(null)}>Cancel</button>
                </div>
              )}
            </li>
          ))}
        </ul>
      </section>
    </div>
  )
}
