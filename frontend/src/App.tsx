import { useEffect, useRef, useState, type Dispatch, type SetStateAction } from 'react'
import AdminView from './components/AdminView'
import ChatView, { type ChatNavigation } from './components/ChatView'
import DashboardView from './components/DashboardView'
import { getHealth } from './api'
import { loadConversations } from './storage'
import type { Conversation, LearnerOption } from './types'

type Tab = 'learn' | 'dashboard' | 'admin'
type Health = 'checking' | 'up' | 'down'

const HEALTH_TEXT: Record<Health, string> = {
  checking: 'Checking server',
  up: 'Server connected',
  down: 'Server unreachable',
}

interface StudyProps {
  courseId: number | null
  setCourseId: Dispatch<SetStateAction<number | null>>
  tab: Tab
  onLearn: () => void
  learner: LearnerOption | null
  onSelect: (next: LearnerOption | null) => void
}

// App keys this subtree by learner. A switch drops drafts, open messages and outstanding view state together.
function StudyViews({ tab, onLearn, learner, onSelect, courseId, setCourseId }: StudyProps) {
  const chat = useRef<ChatNavigation>(null)
  // A learner can visit the dashboard before a progress write has returned.
  const [pendingWrites, setPendingWrites] = useState(0)
  const [conversations, setConversations] = useState<Conversation[]>(
    () => learner === null ? loadConversations() : []
  )
  return (
    <>
      <div className="view" hidden={tab !== 'learn'}>
        <ChatView ref={chat} onSavingChange={(saving) => setPendingWrites((n) => n + (saving ? 1 : -1))}
          isActive={tab === 'learn'} learner={learner} onSelectLearner={onSelect}
          courseId={courseId} setCourseId={setCourseId}
          conversations={conversations} setConversations={setConversations} />
      </div>
      <div className="view" hidden={tab !== 'dashboard'}>
        {tab === 'dashboard' && (
          pendingWrites > 0 ? <p className="admin muted" role="status">Saving progress…</p> : (
            <DashboardView onLearn={onLearn} learner={learner} conversations={conversations}
              onRecommend={(item) => {
                chat.current?.openMaterial(item)
                onLearn()
              }} />
          )
        )}
      </div>
    </>
  )
}

export default function App() {
  const [courseId, setCourseId] = useState<number | null>(null)
  const [learner, setLearner] = useState<LearnerOption | null>(null)
  const [tab, setTab] = useState<Tab>('learn')
  const [health, setHealth] = useState<Health>('checking')

  useEffect(() => {
    let cancelled = false
    let checking = false

    async function checkServer() {
      if (checking) return
      checking = true

      try {
        await getHealth()
        if (!cancelled) setHealth('up')
      } catch {
        if (!cancelled) setHealth('down')
      } finally {
        checking = false
      }
    }

    void checkServer()

    const interval = window.setInterval(
      checkServer,
      10000
    )

    return () => {
      cancelled = true
      window.clearInterval(interval)
    }
  }, [])

  return (
    <div className="app">
      <header className="topbar">
        <div className="brand">LearnOBots</div>

        <nav className="tabs" aria-label="Main">
          <button
            type="button"
            className="tab"
            aria-current={
              tab === 'learn' ? 'page' : undefined
            }
            onClick={() => setTab('learn')}
          >
            Learn
          </button>

          <button
            type="button"
            className="tab"
            aria-current={
              tab === 'dashboard' ? 'page' : undefined
            }
            onClick={() => setTab('dashboard')}
          >
            Dashboard
          </button>

          <button
            type="button"
            className="tab"
            aria-current={
              tab === 'admin' ? 'page' : undefined
            }
            onClick={() => setTab('admin')}
          >
            Admin
          </button>
        </nav>

        <div className="status" data-state={health} role="status">
          <span
            className="status__dot"
            aria-hidden="true"
          />
          {HEALTH_TEXT[health]}
        </div>
      </header>

      <div className="app__body">
        <StudyViews key={learner?.id ?? 'anonymous'} tab={tab} onLearn={() => setTab('learn')}
          courseId={courseId} setCourseId={setCourseId} learner={learner} onSelect={setLearner} />

        <div className="view" hidden={tab !== 'admin'}>
          <AdminView onLearnerChange={(id, next) => {
            setLearner((current) => current?.id === id ? next : current)
          }} />
        </div>
      </div>
    </div>
  )
}
