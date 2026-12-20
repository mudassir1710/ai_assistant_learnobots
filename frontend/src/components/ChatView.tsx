import { useEffect, useImperativeHandle, useRef, useState, type Dispatch, type Ref, type SetStateAction } from 'react'
import { Composer } from './Composer'
import { EmptyState } from './EmptyState'
import { Icon } from './Icons'
import { Message } from './Message'
import { Sidebar } from './Sidebar'
import { SourcesPanel } from './SourcesPanel'
import { ApiError, getChatMessages, getChatSessions, getCourses, sendChat } from '../api'
import { mergeSessions, restoreMessages } from '../lib/history'
import { messageOf, uid } from '../lib/format'
import { saveConversations } from '../storage'
import type { ChatMsg, Conversation, Course, LearnerOption, Recommendation } from '../types'

// Capture identity and time once per message, before React can replay a state updater.
function createMessage(fields: Omit<ChatMsg, 'id'>) {
  return { message: { id: uid(), ...fields }, timestamp: Date.now() }
}

export interface ChatNavigation {
  openMaterial: (item: Recommendation) => void
}

interface Props {
  ref: Ref<ChatNavigation>
  onSavingChange: (saving: boolean) => void
  isActive: boolean
  courseId: number | null
  setCourseId: Dispatch<SetStateAction<number | null>>
  learner: LearnerOption | null
  onSelectLearner: (next: LearnerOption | null) => void
  conversations: Conversation[]
  setConversations: Dispatch<SetStateAction<Conversation[]>>
}

export default function ChatView({
  ref, onSavingChange,
  isActive, courseId, setCourseId, learner, onSelectLearner, conversations, setConversations,
}: Props) {
  const learnerId = learner?.id ?? null
  const [historyLoading, setHistoryLoading] = useState(learnerId !== null)
  const [historyError, setHistoryError] = useState('')
  const [historyAttempt, setHistoryAttempt] = useState(0)
  const [messageError, setMessageError] = useState('')
  const [messageAttempt, setMessageAttempt] = useState(0)
  const [courses, setCourses] = useState<Course[]>([])
  const [coursesLoading, setCoursesLoading] = useState(true)
  const [coursesError, setCoursesError] = useState<string | null>(null)
  const [activeId, setActiveId] = useState<string | null>(null)
  const [target, setTarget] = useState<Recommendation | null>(null)
  const [sending, setSending] = useState(false)
  const [sidebarOpen, setSidebarOpen] = useState(false)
  const [sourcesOpen, setSourcesOpen] = useState(() => window.innerWidth >= 1100)
  const [panelMsgId, setPanelMsgId] = useState<string | null>(null)
  const [highlightKey, setHighlightKey] = useState<string | null>(null)
  const threadRef = useRef<HTMLDivElement>(null)

  useImperativeHandle(ref, () => ({
    openMaterial(item) {
      selectCourse(item.courseId)
      setTarget(item)
      if (window.innerWidth < 1100) setSourcesOpen(false)
    },
  }))

  useEffect(() => {
    if (!isActive) return

    let cancelled = false

    getCourses()
      .then((list) => {
        if (cancelled) return

        setCourses(list)
        setCoursesError(null)

        setCourseId((prev) =>
          list.some((course) => course.id === prev)
            ? prev
            : list[0]?.id ?? null
        )
      })
      .catch((e: unknown) => {
        if (!cancelled) setCoursesError(messageOf(e))
      })
      .finally(() => {
        if (!cancelled) setCoursesLoading(false)
      })

    return () => {
      cancelled = true
    }
  }, [isActive, setCourseId])

  useEffect(() => {
    if (learnerId === null) saveConversations(conversations)
  }, [learnerId, conversations])

  useEffect(() => {
    if (learnerId === null) return
    let cancelled = false
    getChatSessions(learnerId)
      .then((sessions) => {
        if (!cancelled) setConversations((current) => mergeSessions(learnerId, current, sessions))
      })
      .catch((e: unknown) => {
        // A new browser has no ownership cookie until its first successful chat.
        if (cancelled || (e instanceof ApiError && e.status === 403)) return
        setHistoryError(messageOf(e))
      })
      .finally(() => {
        if (!cancelled) setHistoryLoading(false)
      })
    return () => { cancelled = true }
  }, [learnerId, historyAttempt, setConversations])

  const course = courses.find((c) => c.id === courseId) ?? null

  const courseConvs = conversations
    .filter((c) => c.courseId === courseId)
    .sort((a, b) => b.updatedAt - a.updatedAt)

  const active = conversations.find(
    (c) => c.id === activeId && c.courseId === courseId
  ) ?? null

  const messages = active?.messages ?? []
  const unopened = learnerId !== null && !messages.length ? active?.sessionId ?? null : null

  useEffect(() => {
    if (unopened === null || learnerId === null) return
    let cancelled = false
    getChatMessages(learnerId, unopened)
      .then((rows) => {
        if (cancelled) return
        if (!rows.length) {
          setMessageError('No messages are available in this chat.')
          return
        }
        setConversations((current) => restoreMessages(current, learnerId, unopened, rows))
      })
      .catch((e: unknown) => {
        if (!cancelled) setMessageError(messageOf(e))
      })
    return () => { cancelled = true }
  }, [learnerId, unopened, messageAttempt, setConversations])

  const lastAssistant = messages.findLast(
    (m) => m.role === 'assistant' && !m.isError
  ) ?? null

  const panelMsg = messages.find(
    (m) => m.id === panelMsgId
  ) ?? lastAssistant

  useEffect(() => {
    const el = threadRef.current

    if (el) {
      el.scrollTo({
        top: el.scrollHeight,
        behavior: 'smooth',
      })
    }
  }, [messages.length, sending])

  function resetPanel() {
    setTarget(null)
    setMessageError('')
    setPanelMsgId(null)
    setHighlightKey(null)
  }

  function selectCourse(id: number) {
    setCourseId(id)
    setActiveId(null)
    setSidebarOpen(false)
    resetPanel()
  }

  function newChat() {
    setActiveId(null)
    setSidebarOpen(false)
    resetPanel()
  }

  function openConv(id: string) {
    if (id === activeId && messageError) setMessageAttempt((n) => n + 1)
    setActiveId(id)
    setSidebarOpen(false)
    resetPanel()
  }

  function deleteConv(id: string) {
    setConversations((list) =>
      list.filter((c) => c.id !== id)
    )

    if (activeId === id) setActiveId(null)
  }

  function cite(msgId: string, key: string) {
    setPanelMsgId(msgId)
    setHighlightKey(key)
    setSourcesOpen(true)
  }

  async function handleSend(text: string) {
    if (courseId === null || sending || active?.readOnly || unopened !== null) return

    const clean = text.trim()
    if (!clean) return
    setTarget(null)

    const { message: userMsg, timestamp: sentAt } = createMessage({
      role: 'user',
      content: clean,
    })

    const sessionId = active?.sessionId ?? null
    let convId = active?.id ?? null

    if (convId === null) {
      const created = uid()
      convId = created

      const conv: Conversation = {
        id: created,
        sessionId: null,
        learnerId,
        courseId,
        title: clean.slice(0, 60),
        updatedAt: sentAt,
        messages: [userMsg],
      }

      setConversations((list) => [conv, ...list])
      setActiveId(created)
    } else {
      const existing = convId

      setConversations((list) =>
        list.map((c) =>
          c.id === existing
            ? {
                ...c,
                messages: [...c.messages, userMsg],
                updatedAt: sentAt,
              }
            : c
        )
      )
    }

    const targetId = convId
    setSending(true)

    try {
      const reply = await sendChat({
        courseId,
        message: clean,
        sessionId,
        learnerId,
      })

      const { message: botMsg, timestamp: receivedAt } = createMessage({
        role: 'assistant',
        content: reply.answer,
        grounded: reply.grounded,
        sources: reply.sources,
      })

      setConversations((list) =>
        list.map((c) =>
          c.id === targetId
            ? {
                ...c,
                sessionId: reply.sessionId ?? c.sessionId,
                messages: [...c.messages, botMsg],
                updatedAt: receivedAt,
              }
            : c
        )
      )

      setPanelMsgId(botMsg.id)
      setHighlightKey(null)
    } catch (e) {
      const denied = sessionId !== null && e instanceof ApiError && e.status === 403
      const errMsg: ChatMsg = {
        id: uid(),
        role: 'assistant',
        content: denied
          ? learnerId === null
            ? 'This chat can no longer be continued in this browser. Your saved copy is still available.'
            : 'This chat is no longer available for this learner and browser. Start a new chat.'
          : messageOf(e),
        isError: true,
      }

      setConversations((list) =>
        list.map((c) =>
          c.id === targetId
            ? {
                ...c,
                readOnly: denied,
                messages: [...c.messages, errMsg],
              }
            : c
        )
      )
    } finally {
      setSending(false)
    }
  }

  return (
    <div className="chat" data-sources={sourcesOpen}>
      <div
        className="backdrop"
        data-show={sidebarOpen}
        onClick={() => setSidebarOpen(false)}
      />

      <Sidebar
        isActive={isActive}
        learner={learner}
        onSelectLearner={onSelectLearner}
        sending={sending}
        historyLoading={historyLoading}
        historyError={historyError}
        retryHistory={() => {
          setHistoryLoading(true)
          setHistoryError('')
          setHistoryAttempt((n) => n + 1)
        }}
        courses={courses}
        loading={coursesLoading}
        error={coursesError}
        selectedId={courseId}
        conversations={courseConvs}
        activeConvId={active?.id ?? null}
        open={sidebarOpen}
        onSelectCourse={selectCourse}
        onNewChat={newChat}
        onOpenConv={openConv}
        onDeleteConv={deleteConv}
      />

      <main className="chat__main">
        <header className="chat__header">
          <button
            type="button"
            className="icon-btn chat__menu"
            onClick={() => setSidebarOpen(true)}
            aria-label="Open course list"
          >
            <Icon name="menu" size={18} />
          </button>

          <div className="chat__title">
            {course ? course.title : 'LearnOBots'}
            {learner && <span className="chat__learner">{learner.name} (#{learner.id})</span>}
          </div>

          <button
            type="button"
            className="btn btn--ghost"
            aria-pressed={sourcesOpen}
            onClick={() => setSourcesOpen((v) => !v)}
          >
            <Icon name="panel" />
            Sources
          </button>
        </header>

        <div className="thread" ref={threadRef}>
          <div className="thread__inner">
            {target && courseId !== target.courseId && (
              <p className="notice notice--error" role="alert">
                The recommended course is no longer available. Return to the dashboard for updated recommendations.
              </p>
            )}
            {!course && !coursesLoading && !coursesError && (
              <p className="muted">
                Select a course to begin.
              </p>
            )}

            {unopened !== null && (messageError ? (
              <div className="notice notice--error" role="alert">
                <p>{messageError}</p>
                <div className="form-row">
                  <button className="btn" onClick={() => {
                    setMessageError('')
                    setMessageAttempt((n) => n + 1)
                  }}>Try again</button>
                  <button className="btn" onClick={newChat}>New chat</button>
                </div>
              </div>
            ) : <p className="muted" role="status">Loading chat…</p>)}

            {isActive && course && unopened === null && messages.length === 0 && (
              <EmptyState
                key={course.id}
                targetId={target?.courseId === course.id ? target.materialId : null}
                onSavingChange={onSavingChange}
                learnerId={learnerId}
                course={course}
                onAsk={handleSend}
              />
            )}

            {messages.map((m) => (
              <Message
                key={m.id}
                msg={m}
                isPanelMessage={panelMsg?.id === m.id}
                highlightKey={highlightKey}
                onCite={cite}
              />
            ))}

            {sending && (
              <p className="thinking" role="status">
                LearnOBots is writing an answer
              </p>
            )}
          </div>
        </div>

        {course && active?.readOnly && (
          <div className="composer">
            <button type="button" className="btn btn--primary" onClick={newChat}>
              Start a new chat
            </button>
          </div>
        )}

        {course && unopened === null && !active?.readOnly && (
          <Composer
            disabled={sending}
            placeholder={`Ask a question about ${course.title}`}
            onSend={handleSend}
          />
        )}
      </main>

      <SourcesPanel
        open={sourcesOpen}
        onClose={() => setSourcesOpen(false)}
        message={panelMsg}
        highlightKey={highlightKey}
      />
    </div>
  )
}
