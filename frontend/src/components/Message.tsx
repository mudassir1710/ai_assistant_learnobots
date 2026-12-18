import { useEffect, useRef, useState } from 'react'
import { Icon } from './Icons'
import { Markdown } from './Markdown'
import type { ChatMsg } from '../types'
import { sourceKey, sourceLabel } from '../lib/format'

interface Props {
  msg: ChatMsg
  isPanelMessage: boolean
  highlightKey: string | null
  onCite: (msgId: string, key: string) => void
}

function GroundedBadge({ grounded }: { grounded: boolean }) {
  return grounded ? (
    <span className="badge badge--verified">
      <Icon name="verified" size={13} />
      Based on course material
    </span>
  ) : (
    <span className="badge badge--general">
      <Icon name="general" size={13} />
      General knowledge
    </span>
  )
}

export function Message({
  msg,
  isPanelMessage,
  highlightKey,
  onCite,
}: Props) {
  const [copyStatus, setCopyStatus] = useState('')
  const timer = useRef<number | null>(null)

  useEffect(() => {
    return () => {
      if (timer.current !== null) {
        window.clearTimeout(timer.current)
      }
    }
  }, [])

  async function copyAnswer() {
    try {
      await navigator.clipboard.writeText(msg.content)
      setCopyStatus('Copied!')
    } catch {
      setCopyStatus('Unable to copy')
    }

    if (timer.current !== null) {
      window.clearTimeout(timer.current)
    }

    timer.current = window.setTimeout(() => {
      setCopyStatus('')
    }, 2000)
  }

  if (msg.role === 'user') {
    return (
      <div className="msg msg--user">
        <div className="bubble">{msg.content}</div>
      </div>
    )
  }

  if (msg.isError) {
    return (
      <div className="msg">
        <div className="notice notice--error" role="alert">
          {msg.content}
        </div>
      </div>
    )
  }

  const sources = msg.sources ?? []

  return (
    <div className="msg msg--assistant">
      <div className="msg__head">
        <span className="msg__author">LearnOBots</span>

        <GroundedBadge grounded={Boolean(msg.grounded)} />
      </div>

      <Markdown text={msg.content} />

      {sources.length > 0 && (
        <div
          className="cites"
          aria-label="Sources used for this answer"
        >
          {sources.map((s) => {
            const key = sourceKey(s)
            const active =
              isPanelMessage && highlightKey === key

            return (
              <button
                key={key}
                type="button"
                className="cite"
                data-active={active}
                onClick={() => onCite(msg.id, key)}
              >
                <Icon name="file" size={13} />
                {sourceLabel(s)}
              </button>
            )
          })}
        </div>
      )}

      <div
        style={{
          display: 'flex',
          alignItems: 'center',
          gap: 8,
          marginTop: 12,
        }}
      >
        <button
          type="button"
          className="btn btn--ghost"
          onClick={copyAnswer}
          aria-label="Copy answer to clipboard"
        >
          Copy answer
        </button>

        <span className="muted" role="status">
          {copyStatus}
        </span>
      </div>
    </div>
  )
}