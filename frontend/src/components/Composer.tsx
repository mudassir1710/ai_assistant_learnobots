import { useEffect, useRef, useState } from 'react'
import type { KeyboardEvent } from 'react'
import { Icon } from './Icons'

interface Props {
  disabled: boolean
  placeholder: string
  onSend: (text: string) => void
}

const MAX = 2000

export function Composer({ disabled, placeholder, onSend }: Props) {
  const [text, setText] = useState('')
  const ref = useRef<HTMLTextAreaElement>(null)

  const remaining = MAX - text.length

  useEffect(() => {
    const el = ref.current
    if (!el) return

    el.style.height = 'auto'
    el.style.height = `${Math.min(el.scrollHeight, 160)}px`
  }, [text])

  function submit() {
    const clean = text.trim()

    if (!clean || disabled) return

    onSend(clean)
    setText('')
  }

  function clearDraft() {
    setText('')
    ref.current?.focus()
  }

  function onKeyDown(e: KeyboardEvent<HTMLTextAreaElement>) {
    if (
      e.key === 'Enter' &&
      !e.shiftKey &&
      !e.nativeEvent.isComposing
    ) {
      e.preventDefault()
      submit()
    }
  }

  return (
    <div className="composer">
      <div className="composer__box">
        <textarea
          ref={ref}
          rows={1}
          value={text}
          maxLength={MAX}
          placeholder={placeholder}
          aria-label="Your question"
          aria-describedby="composer-hint"
          onChange={(e) => setText(e.target.value)}
          onKeyDown={onKeyDown}
        />

        <button
          type="button"
          className="send"
          onClick={submit}
          disabled={disabled || !text.trim()}
          aria-label={disabled ? 'Waiting for answer' : 'Send question'}
        >
          <Icon name="send" size={18} />
        </button>
      </div>

      <div
        style={{
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          gap: 8,
          marginTop: 8,
          flexWrap: 'wrap',
        }}
      >
        <span
          className="composer__hint"
          style={{
            color: remaining <= 100 ? '#dc2626' : undefined,
          }}
        >
          {text.length} / {MAX} characters
        </span>

        {text.length > 0 && (
          <button
            type="button"
            className="btn btn--small"
            onClick={clearDraft}
          >
            Clear draft
          </button>
        )}
      </div>

      {remaining === 0 && (
        <p className="composer__hint" role="status">
          Character limit reached.
        </p>
      )}

      {disabled && (
        <p className="composer__hint" role="status">
          Waiting for LearnOBots to respond...
        </p>
      )}

      <p className="composer__hint" id="composer-hint">
        Enter to send, Shift+Enter for a new line.
        Answers can be wrong, so check the sources.
      </p>
    </div>
  )
}