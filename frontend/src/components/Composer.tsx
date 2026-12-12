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

  function onKeyDown(e: KeyboardEvent<HTMLTextAreaElement>) {
    if (e.key === 'Enter' && !e.shiftKey && !e.nativeEvent.isComposing) {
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
          onChange={(e) => setText(e.target.value)}
          onKeyDown={onKeyDown}
        />
        <button
          type="button"
          className="send"
          onClick={submit}
          disabled={disabled || !text.trim()}
          aria-label="Send question"
        >
          <Icon name="send" size={18} />
        </button>
      </div>
      <p className="composer__hint">
        {text.length > 1800 ? `${text.length} / ${MAX} characters. ` : ''}
        Enter to send, Shift+Enter for a new line. Answers can be wrong, so check the sources.
      </p>
    </div>
  )
}
