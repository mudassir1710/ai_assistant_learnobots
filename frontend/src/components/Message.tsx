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
      Verified from course material
    </span>
  ) : (
    <span className="badge badge--general">
      <Icon name="general" size={13} />
      General knowledge
    </span>
  )
}

export function Message({ msg, isPanelMessage, highlightKey, onCite }: Props) {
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
        <div className="cites" aria-label="Sources used for this answer">
          {sources.map((s) => {
            const key = sourceKey(s)
            const active = isPanelMessage && highlightKey === key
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
    </div>
  )
}
