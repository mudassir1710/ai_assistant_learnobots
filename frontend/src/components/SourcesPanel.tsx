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

export function SourcesPanel({
  open,
  onClose,
  message,
  highlightKey,
}: Props) {
  const listRef = useRef<HTMLUListElement>(null)

  const sources = Array.from(
    new Map(
      (message?.sources ?? []).map((source) => [
        sourceKey(source),
        source,
      ])
    ).values()
  )

  const documentCount = new Set(
    sources.map((source) => source.resourceId)
  ).size

  useEffect(() => {
    if (!open || !highlightKey || !listRef.current) return

    const element = Array.from(listRef.current.children).find(
      (child) => child.getAttribute('data-key') === highlightKey
    )

    element?.scrollIntoView({
      block: 'nearest',
      behavior: 'smooth',
    })
  }, [open, highlightKey, message?.id])

  return (
    <aside
      className="sources"
      aria-label="Sources"
      aria-hidden={!open}
      inert={!open}
    >
      <div className="sources__inner">
        <div className="sources__head">
          <h2>Sources</h2>

          <button
            type="button"
            className="icon-btn"
            onClick={onClose}
            aria-label="Close sources panel"
          >
            <Icon name="close" />
          </button>
        </div>

        {!message && (
          <p className="sources__note">
            Ask a question to see the references used
            in your answer.
          </p>
        )}

        {message && !message.grounded && (
          <p className="sources__note">
            This answer is based on general knowledge.
            Always compare it with your course notes.
          </p>
        )}

        {message && message.grounded && sources.length === 0 && (
          <p className="sources__note">
            This answer is marked as based on course
            material, but no source references were provided.
          </p>
        )}

        {sources.length > 0 && (
          <>
            <p className="sources__note">
              {sources.length} unique{' '}
              {sources.length === 1 ? 'reference' : 'references'}
              {' from '}
              {documentCount}{' '}
              {documentCount === 1 ? 'document' : 'documents'}.
            </p>

            <ul className="sources__list" ref={listRef}>
              {sources.map((source, index) => {
                const key = sourceKey(source)

                return (
                  <li
                    key={key}
                    data-key={key}
                    className="source-card"
                    data-active={highlightKey === key}
                  >
                    <Icon name="file" size={16} />

                    <div>
                      <div className="source-card__title">
                        {index + 1}. {source.title}
                      </div>

                      <div className="source-card__meta">
                        {source.page != null && source.page > 0
                          ? `Page ${source.page}`
                          : 'Whole document'}
                      </div>
                    </div>
                  </li>
                )
              })}
            </ul>

            <p
              className="sources__note"
              style={{ marginTop: 12 }}
            >
              Review the original course materials
              to confirm the accuracy of the answer.
            </p>
          </>
        )}
      </div>
    </aside>
  )
}