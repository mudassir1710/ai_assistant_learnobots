import { useEffect, useState } from 'react'
import AdminView from './components/AdminView'
import ChatView from './components/ChatView'
import { getHealth } from './api'

type Tab = 'learn' | 'admin'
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
    getHealth()
      .then(() => {
        if (!cancelled) setHealth('up')
      })
      .catch(() => {
        if (!cancelled) setHealth('down')
      })
    return () => {
      cancelled = true
    }
  }, [])

  return (
    <div className="app">
      <header className="topbar">
        <div className="brand">LearnOBots</div>
        <nav className="tabs" aria-label="Main">
          <button type="button" className="tab" aria-current={tab === 'learn' ? 'page' : undefined} onClick={() => setTab('learn')}>
            Learn
          </button>
          <button type="button" className="tab" aria-current={tab === 'admin' ? 'page' : undefined} onClick={() => setTab('admin')}>
            Admin
          </button>
        </nav>
        <div className="status" data-state={health} role="status">
          <span className="status__dot" aria-hidden="true" />
          {HEALTH_TEXT[health]}
        </div>
      </header>
      <div className="app__body">
        <div className="view" hidden={tab !== 'learn'}>
          <ChatView />
        </div>
        <div className="view" hidden={tab !== 'admin'}>
          <AdminView />
        </div>
      </div>
    </div>
  )
}
