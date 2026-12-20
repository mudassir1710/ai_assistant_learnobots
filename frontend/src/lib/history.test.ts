import { describe, expect, it } from 'vitest'
import { mergeSessions, restoreMessages } from './history'
import type { HistoryMessage } from '../types'

const session = { id: 12, courseId: 3, createdAt: '2026-12-20T12:00:00' }
const rows: HistoryMessage[] = [
  { id: 31, role: 'student', content: 'Question A', grounded: false, createdAt: session.createdAt },
  { id: 32, role: 'assistant', content: 'Response A', grounded: true, createdAt: session.createdAt },
]

describe('Learner history', () => {
  it('drops other learners and anonymous chats when switching', () => {
    const first = restoreMessages(mergeSessions(7, [], [session]), 7, session.id, rows)
    const anonymous = { ...first[0], learnerId: null }
    const next = mergeSessions(9, [...first, anonymous], [{ ...session, id: 13 }])
    expect(next).toHaveLength(1)
    expect(next[0].learnerId).toBe(9)
    expect(next[0].messages).toEqual([])
    expect(next[0].title).not.toContain('Question A')
    expect(mergeSessions(9, first, [])).toEqual([])
  })

  it('does not apply delayed responses to another learner or session', () => {
    const next = mergeSessions(9, [], [session])
    expect(restoreMessages(next, 7, session.id, rows)).toEqual(next)
    expect(restoreMessages(next, 9, 99, rows)).toEqual(next)
  })

  it('restores roles and grounding, then keeps local messages when a list arrives late', () => {
    const current = restoreMessages(mergeSessions(7, [], [session]), 7, session.id, rows)
    expect(current[0].title).toBe('Question A')
    expect(current[0].messages.map((m) => m.role)).toEqual(['user', 'assistant'])
    expect(current[0].messages[1].grounded).toBe(true)
    expect(mergeSessions(7, current, [session, session])).toEqual(current)
    expect(restoreMessages(current, 7, session.id, rows.slice(0, 1))).toEqual(current)
  })
})
