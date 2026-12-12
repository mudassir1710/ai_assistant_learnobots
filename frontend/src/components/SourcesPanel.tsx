import { useEffect, useRef } from 'react'
import { Icon } from './Icons'
import type { ChatMsg } from '../types'
import { sourceKey } from '../lib/format'

interface Props {
  open: boolean
  onClose: () => void
  message: ChatMsg | null
  highlightKey: string | null
}

export function SourcesPanel({ open, onClose, message, highlightKey }: Props) {
  const listRef = useRef<HTMLUListElement>(null)

  useEffect(() => {
    if (!open || !highlightKey || !listRef.current) return
    const el = listRef.current.querySelector(`[data-key="${highlightKey}"]`)
    if (el) el.scrollIntoView({ block: 'nearest', behavior: 'smooth' })
  }, [open, highlightKey, message?.id])

  const sources = message?.sources ?? []

  return (
    <aside className="sources" aria-label="Sources" aria-hidden={!open}>
      <div className="sources__inner">
        <div className="sources__head">
          <h2>Sources</h2>
          <button type="button" className="icon-btn" onClick={onClose} aria-label="Close sources panel">
            <Icon name="close" />
          </button>
        </div>

        {!message && <p className="sources__note">Sources for an answer appear here.</p>}

        {message && sources.length === 0 && (
          <p className="sources__note">
            This answer is not based on course material. Treat it as general knowledge and check it against
            your own notes.
          </p>
        )}

        {sources.length > 0 && (
          <ul className="sources__list" ref={listRef}>
            {sources.map((s) => {
              const key = sourceKey(s)
              return (
                <li key={key} data-key={key} className="source-card" data-active={highlightKey === key}>
                  <Icon name="file" size={16} />
                  <div>
                    <div className="source-card__title">{s.title}</div>
                    <div className="source-card__meta">{s.page ? `Page ${s.page}` : 'Whole document'}</div>
                  </div>
                </li>
              )
            })}
          </ul>
        )}
      </div>
    </aside>
  )
}
