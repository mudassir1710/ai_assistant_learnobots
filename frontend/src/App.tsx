import { useEffect, useState } from 'react'
import AdminView from './components/AdminView'
import ChatView from './components/ChatView'
import DashboardView from './components/DashboardView'
import { getHealth } from './api'

type Tab = 'learn' | 'dashboard' | 'admin'
type Health = 'checking' | 'up' | 'down'

const HEALTH_TEXT: Record<Health, string> = {
  checking: 'Checking server',
  up: 'Server connected',
  down: 'Server unreachable',
}

export default function App() {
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
        <div className="view" hidden={tab !== 'learn'}>
          <ChatView isActive={tab === 'learn'} />
        </div>

        <div className="view" hidden={tab !== 'dashboard'}>
          <DashboardView
            isActive={tab === 'dashboard'}
            onLearn={() => setTab('learn')}
          />
        </div>

        <div className="view" hidden={tab !== 'admin'}>
          <AdminView />
        </div>
      </div>
    </div>
  )
}
