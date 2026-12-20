import type { ChatMsg, ChatSession, Conversation, HistoryMessage } from '../types'
import { formatDate } from './format'

// A new learner workspace starts empty. Only the browser-authorized server response can restore it.
export function mergeSessions(
  learnerId: number, current: Conversation[], sessions: ChatSession[]
): Conversation[] {
  const scoped = current.filter((c) => c.learnerId === learnerId)
  const known = new Set(scoped.map((c) => c.sessionId))
  for (const session of sessions) {
    if (known.has(session.id)) continue
    known.add(session.id)
    scoped.push({
      id: `session-${session.id}`,
      learnerId,
      courseId: session.courseId,
      sessionId: session.id,
      title: `Chat #${session.id} · ${formatDate(session.createdAt)}`,
      updatedAt: Date.parse(session.createdAt),
      messages: [],
    })
  }
  return scoped
}

export function restoreMessages(
  current: Conversation[], learnerId: number, sessionId: number, rows: HistoryMessage[]
): Conversation[] {
  const messages = rows.map((row): ChatMsg => ({
    id: `message-${row.id}`,
    role: row.role === 'student' ? 'user' : 'assistant',
    content: row.content,
    grounded: row.grounded,
  }))
  const first = messages.find((message) => message.role === 'user')
  const last = rows.at(-1)
  return current.map((chat) => {
    if (chat.learnerId !== learnerId || chat.sessionId !== sessionId || chat.messages.length) return chat
    return {
      ...chat,
      title: first?.content.slice(0, 60) ?? chat.title,
      updatedAt: last ? Date.parse(last.createdAt) : chat.updatedAt,
      messages,
    }
  })
}
