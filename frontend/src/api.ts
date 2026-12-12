import type { ChatReply, Course, Material } from './types'

const BASE = (import.meta.env.VITE_API_URL as string | undefined) ?? 'http://localhost:8080'

export class ApiError extends Error {
  status: number

  constructor(message: string, status: number) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

async function request<T>(path: string, init: RequestInit = {}, adminKey?: string): Promise<T> {
  const headers = new Headers(init.headers)
  if (adminKey) headers.set('X-Admin-Key', adminKey)
  if (typeof init.body === 'string' && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json')
  }

  let res: Response
  try {
    res = await fetch(`${BASE}${path}`, { ...init, headers })
  } catch {
    throw new ApiError('Cannot reach the server. Check that the backend is running.', 0)
  }

  if (!res.ok) {
    let message = `Request failed (status ${res.status}).`
    try {
      const data = await res.json()
      if (data && typeof data.error === 'string') message = data.error
    } catch {
      // The error body was not JSON; keep the generic message.
    }
    throw new ApiError(message, res.status)
  }

  if (res.status === 204) return undefined as T
  return (await res.json()) as T
}

export interface ChatPayload {
  courseId: number
  message: string
  sessionId: number | null
  learnerId: number | null
}

export interface CourseInput {
  title: string
  description: string
}

export const getHealth = () => request<{ status: string; message: string }>('/api/health')
export const getCourses = () => request<Course[]>('/api/courses')
export const getCourseMaterials = (courseId: number) =>
  request<Material[]>(`/api/courses/${courseId}/materials`)
export const sendChat = (payload: ChatPayload) =>
  request<ChatReply>('/api/chat', { method: 'POST', body: JSON.stringify(payload) })

export const adminListCourses = (key: string) => request<Course[]>('/api/admin/courses', {}, key)
export const adminCreateCourse = (key: string, input: CourseInput) =>
  request<Course>('/api/admin/courses', { method: 'POST', body: JSON.stringify(input) }, key)
export const adminUpdateCourse = (key: string, id: number, input: CourseInput) =>
  request<Course>(`/api/admin/courses/${id}`, { method: 'PUT', body: JSON.stringify(input) }, key)
export const adminDeleteCourse = (key: string, id: number) =>
  request<void>(`/api/admin/courses/${id}`, { method: 'DELETE' }, key)

export const adminListMaterials = (key: string, courseId: number) =>
  request<Material[]>(`/api/admin/courses/${courseId}/materials`, {}, key)
export const adminDeleteMaterial = (key: string, id: number) =>
  request<void>(`/api/admin/materials/${id}`, { method: 'DELETE' }, key)

export function adminUploadMaterial(key: string, courseId: number, file: File, title: string) {
  const form = new FormData()
  form.append('file', file)
  if (title.trim()) form.append('title', title.trim())
  return request<Material>(`/api/admin/courses/${courseId}/materials`, { method: 'POST', body: form }, key)
}
