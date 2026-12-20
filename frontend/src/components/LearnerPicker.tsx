import { useEffect, useState } from 'react'
import { getLearners } from '../api'
import { messageOf } from '../lib/format'
import type { LearnerOption } from '../types'

interface Props {
  learner: LearnerOption | null
  onSelect: (learner: LearnerOption | null) => void
  disabled: boolean
}

export function LearnerPicker({ learner, onSelect, disabled }: Props) {
  const [options, setOptions] = useState<LearnerOption[] | null>(null)
  const [error, setError] = useState('')
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    let cancelled = false
    getLearners().then((list) => {
      if (cancelled) return
      setOptions(list)
      if (learner) {
        const found = list.find((item) => item.id === learner.id)
        if (!found || found.name !== learner.name) onSelect(found ?? null)
      }
    }).catch((e: unknown) => {
      if (!cancelled) setError(messageOf(e))
    })
    return () => { cancelled = true }
  }, [learner, onSelect, attempt])

  return (
    <div className="sidebar__block learner-picker">
      <label className="sidebar__label" htmlFor="learner-picker">Demo learner</label>
      <select id="learner-picker" className="input" value={learner?.id ?? ''} disabled={disabled}
        onChange={(e) => onSelect(options?.find((row) => row.id === Number(e.target.value)) ?? null)}>
        <option value="">Anonymous</option>
        {(options ?? (learner ? [learner] : [])).map((row) => (
          <option key={row.id} value={row.id}>{row.name} (#{row.id})</option>
        ))}
      </select>
      <p className="sidebar__note">
        Synthetic profiles only. Selection does not sign you in. Anyone can change demo progress.
      </p>
      {error ? (
        <div className="sidebar__note sidebar__note--error" role="alert">
          Could not load learners. {error}
          <button type="button" className="btn" onClick={() => {
            setError('')
            setAttempt((n) => n + 1)
          }}>Retry</button>
        </div>
      ) : options === null ? (
        <p role="status" className="sidebar__note">Loading learners…</p>
      ) : options.length === 0 && (
        <p className="sidebar__note">No demo learners yet. An administrator can add one.</p>
      )}
    </div>
  )
}
