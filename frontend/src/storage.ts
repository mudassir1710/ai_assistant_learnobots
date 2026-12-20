import type { Conversation } from './types'

const CONV_KEY = 'learnobots.conversations.v1'
const ADMIN_KEY = 'learnobots.adminKey'

let adminKey = ''

// Remove any admin key saved by the previous version.
try {
  sessionStorage.removeItem(ADMIN_KEY)
} catch {
  // Browser storage may be unavailable.
}

export function loadConversations(): Conversation[] {
  try {
    const raw = localStorage.getItem(CONV_KEY)

    if (!raw) return []

    const data: unknown = JSON.parse(raw)

    return Array.isArray(data)
      ? (data as Conversation[]).filter((chat) => chat && chat.learnerId == null)
      : []
  } catch {
    return []
  }
}

export function saveConversations(list: Conversation[]): void {
  try {
    localStorage.setItem(
      CONV_KEY,
      JSON.stringify(list.filter((chat) => chat.learnerId == null).slice(0, 50))
    )
  } catch {
    // Storage is full or blocked.
  }
}

// Keep the admin key in memory only.
export function getAdminKey(): string {
  return adminKey
}

export function setAdminKey(key: string): void {
  adminKey = key
}

export function clearAdminKey(): void {
  adminKey = ''
}