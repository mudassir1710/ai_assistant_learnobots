import type { Conversation } from './types'

const CONV_KEY = 'learnobots.conversations.v1'
const ADMIN_KEY = 'learnobots.adminKey'

export function loadConversations(): Conversation[] {
  try {
    const raw = localStorage.getItem(CONV_KEY)
    if (!raw) return []
    const data: unknown = JSON.parse(raw)
    return Array.isArray(data) ? (data as Conversation[]) : []
  } catch {
    return []
  }
}

export function saveConversations(list: Conversation[]): void {
  try {
    localStorage.setItem(CONV_KEY, JSON.stringify(list.slice(0, 50)))
  } catch {
    // Storage is full or blocked; history is simply not saved.
  }
}

// The admin key lives in sessionStorage only, so it disappears when the tab closes.
export function getAdminKey(): string {
  try {
    return sessionStorage.getItem(ADMIN_KEY) ?? ''
  } catch {
    return ''
  }
}

export function setAdminKey(key: string): void {
  try {
    sessionStorage.setItem(ADMIN_KEY, key)
  } catch {
    // Ignore: the key then only lives in memory.
  }
}

export function clearAdminKey(): void {
  try {
    sessionStorage.removeItem(ADMIN_KEY)
  } catch {
    // Ignore.
  }
}
