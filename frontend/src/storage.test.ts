import {
  describe,
  expect,
  it,
  beforeEach,
  afterEach,
  vi,
} from 'vitest'

import {
  loadConversations,
  saveConversations,
  getAdminKey,
  setAdminKey,
  clearAdminKey,
} from './storage'

import type { Conversation } from './types'

const storage = new Map<string, string>()

const conversation: Conversation = {
  id: 'test-chat',
  sessionId: null,
  courseId: 1,
  title: 'Software Engineering',
  updatedAt: 1000,
  messages: [],
}

beforeEach(() => {
  storage.clear()
  clearAdminKey()

  vi.stubGlobal('localStorage', {
    getItem: (key: string) =>
      storage.get(key) ?? null,

    setItem: (key: string, value: string) =>
      storage.set(key, value),

    removeItem: (key: string) =>
      storage.delete(key),

    clear: () => storage.clear(),
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('Conversation storage', () => {
  it('returns an empty list when no chats exist', () => {
    expect(loadConversations()).toEqual([])
  })

  it('saves and retrieves conversations', () => {
    saveConversations([conversation])

    expect(loadConversations())
      .toEqual([conversation])
  })

  it('keeps a denied chat readable after refresh with its original session ID', () => {
    const cached: Conversation = {
      ...conversation,
      sessionId: 42,
      readOnly: true,
      messages: [{ id: '1', role: 'assistant', content: 'Saved reply' }],
    }
    saveConversations([cached])
    expect(loadConversations()).toEqual([cached])
  })

  it('never puts linked messages in the anonymous cache or restores them from it', () => {
    const linked = { ...conversation, learnerId: 7, title: 'Only in memory' }
    saveConversations([conversation, linked])
    expect(loadConversations()).toEqual([conversation])
    expect([...storage.values()].join('')).not.toContain(linked.title)
    storage.set('learnobots.conversations.v1', JSON.stringify([linked, conversation]))
    expect(loadConversations()).toEqual([conversation])
  })

  it('handles corrupted storage data', () => {
    storage.set(
      'learnobots.conversations.v1',
      'invalid JSON'
    )

    expect(loadConversations()).toEqual([])
  })

  it('rejects non-array storage data', () => {
    storage.set(
      'learnobots.conversations.v1',
      '{"invalid":true}'
    )

    expect(loadConversations()).toEqual([])
  })

  it('limits saved conversations to 50', () => {
    const conversations = Array.from(
      { length: 60 },
      (_, index) => ({
        ...conversation,
        id: `chat-${index}`,
      })
    )

    saveConversations(conversations)

    expect(loadConversations()).toHaveLength(50)
  })
})

describe('Admin credential handling', () => {
  it('stores the admin key in memory', () => {
    setAdminKey('test-key')

    expect(getAdminKey()).toBe('test-key')
  })

  it('clears the admin key', () => {
    setAdminKey('test-key')
    clearAdminKey()

    expect(getAdminKey()).toBe('')
  })

  it('does not persist the admin key in local storage', () => {
    setAdminKey('test-key')

    expect(storage.size).toBe(0)
  })
})
