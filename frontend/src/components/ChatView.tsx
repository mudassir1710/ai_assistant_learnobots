import { useEffect, useRef, useState } from 'react'
import { Composer } from './Composer'
import { EmptyState } from './EmptyState'
import { Icon } from './Icons'
import { Message } from './Message'
import { Sidebar } from './Sidebar'
import { SourcesPanel } from './SourcesPanel'
import { ApiError, getCourseMaterials, getCourses, sendChat } from '../api'
import { messageOf, uid } from '../lib/format'
import { loadConversations, saveConversations } from '../storage'
import type { ChatMsg, Conversation, Course, Material } from '../types'

export default function ChatView({ isActive }: { isActive: boolean }) {
  const [courses, setCourses] = useState<Course[]>([])
  const [coursesLoading, setCoursesLoading] = useState(true)
  const [coursesError, setCoursesError] = useState<string | null>(null)
  const [courseId, setCourseId] = useState<number | null>(null)
  const [materials, setMaterials] = useState<Material[] | null>(null)
  const [materialsError, setMaterialsError] = useState<string | null>(null)
  const [conversations, setConversations] = useState<Conversation[]>(() => loadConversations())
  const [activeId, setActiveId] = useState<string | null>(null)
  const [sending, setSending] = useState(false)
  const [sidebarOpen, setSidebarOpen] = useState(false)
  const [sourcesOpen, setSourcesOpen] = useState(() => window.innerWidth >= 1100)
  const [panelMsgId, setPanelMsgId] = useState<string | null>(null)
  const [highlightKey, setHighlightKey] = useState<string | null>(null)
  const threadRef = useRef<HTMLDivElement>(null)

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
  }, [isActive])

  useEffect(() => {
    if (!isActive || courseId === null) return

    let cancelled = false
    setMaterials(null)
    setMaterialsError(null)

    getCourseMaterials(courseId)
      .then((list) => {
        if (!cancelled) setMaterials(list)
      })
      .catch((e: unknown) => {
        if (!cancelled) setMaterialsError(messageOf(e))
      })

    return () => {
      cancelled = true
    }
  }, [courseId, isActive])

  useEffect(() => {
    saveConversations(conversations)
  }, [conversations])

  const course = courses.find((c) => c.id === courseId) ?? null

  const courseConvs = conversations
    .filter((c) => c.courseId === courseId)
    .sort((a, b) => b.updatedAt - a.updatedAt)

  const active = conversations.find(
    (c) => c.id === activeId && c.courseId === courseId
  ) ?? null

  const messages = active?.messages ?? []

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

  async function send(text: string) {
    if (courseId === null || sending || active?.readOnly) return

    const clean = text.trim()
    if (!clean) return

    const userMsg: ChatMsg = {
      id: uid(),
      role: 'user',
      content: clean,
    }

    const sessionId = active?.sessionId ?? null
    let convId = active?.id ?? null

    if (convId === null) {
      const created = uid()
      convId = created

      const conv: Conversation = {
        id: created,
        sessionId: null,
        courseId,
        title: clean.slice(0, 60),
        updatedAt: Date.now(),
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
                updatedAt: Date.now(),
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
        learnerId: null,
      })

      const botMsg: ChatMsg = {
        id: uid(),
        role: 'assistant',
        content: reply.answer,
        grounded: reply.grounded,
        sources: reply.sources,
      }

      setConversations((list) =>
        list.map((c) =>
          c.id === targetId
            ? {
                ...c,
                sessionId: reply.sessionId ?? c.sessionId,
                messages: [...c.messages, botMsg],
                updatedAt: Date.now(),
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
          ? 'This chat can no longer be continued in this browser. Your saved copy is still available.'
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
            {!course && !coursesLoading && !coursesError && (
              <p className="muted">
                Select a course to begin.
              </p>
            )}

            {course && messages.length === 0 && (
              <EmptyState
                course={course}
                materials={materials}
                materialsError={materialsError}
                onAsk={send}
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

        {course && !active?.readOnly && (
          <Composer
            disabled={sending}
            placeholder={`Ask a question about ${course.title}`}
            onSend={send}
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
