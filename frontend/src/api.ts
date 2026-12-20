import type {
  ChatReply, ChatSession, Course, HistoryMessage, Learner, LearnerDashboard, LearnerOption,
  Material, MaterialProgress, ProgressStatus,
} from './types'

const BASE =
  (import.meta.env.VITE_API_URL as string | undefined) ??
  'http://localhost:8080'

const REQUEST_TIMEOUT = 30_000
// Up to two Groq requests (5s connect + 30s read each), plus retrieval and saving.
const CHAT_TIMEOUT = 2 * (5_000 + 30_000) + 10_000

export class ApiError extends Error {
  status: number

  constructor(message: string, status: number) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

const ERROR_MESSAGES: Record<number, string> = {
  400: 'Invalid input. Please check your information and try again.',
  401: 'Incorrect admin key. Please enter the correct key.',
  403: 'You do not have permission to perform this action.',
  404: 'The requested resource could not be found.',
  409: 'A learner with that email already exists.',
  413: 'The uploaded file is too large.',
  429: 'Too many requests. Please wait a moment and try again.',
  500: 'Something went wrong on the server. Please try again.',
  503: 'The AI service is unavailable right now.',
}

async function request<T>(
  path: string,
  init: RequestInit = {},
  adminKey?: string
): Promise<T> {
  const headers = new Headers(init.headers)

  if (adminKey) {
    headers.set('X-Admin-Key', adminKey)
  }

  if (
    typeof init.body === 'string' &&
    !headers.has('Content-Type')
  ) {
    headers.set('Content-Type', 'application/json')
  }

  const controller = new AbortController()

  const timeout = window.setTimeout(
    () => controller.abort(),
    path === '/api/chat' ? CHAT_TIMEOUT : REQUEST_TIMEOUT
  )

  try {
    const res = await fetch(`${BASE}${path}`, {
      ...init,
      headers,
      signal: controller.signal,
    })

    if (!res.ok) {
      let message =
        ERROR_MESSAGES[res.status] ??
        `Request failed (status ${res.status}).`

      try {
        const data = await res.json()

        // Preserve the chat contract without displaying arbitrary provider or server diagnostics.
        const detail = data?.error
        if (typeof detail === 'string' && detail.trim() && (
          res.status === 400 || res.status === 403 ||
          (res.status === 404 && detail === 'Course not found.') ||
          detail === ERROR_MESSAGES[res.status]
        )) {
          message = detail
        }
      } catch {
        if (controller.signal.aborted) {
          throw new ApiError('The request timed out. Please try again.', 408)
        }
      }

      throw new ApiError(message, res.status)
    }

    if (res.status === 204) {
      return undefined as T
    }

    return (await res.json()) as T

  } catch (error) {
    if (error instanceof ApiError) {
      throw error
    }

    if (controller.signal.aborted) {
      throw new ApiError(
        'The server is taking too long to respond. Please try again.',
        408
      )
    }

    if (error instanceof SyntaxError) {
      throw new ApiError(
        'The server returned an invalid response.',
        0
      )
    }

    throw new ApiError(
      'Cannot connect to the server. Please check that the backend is running.',
      0
    )
  } finally {
    window.clearTimeout(timeout)
  }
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

export const getHealth = () =>
  request<{ status: string; message: string }>('/api/health')

export const getCourses = () =>
  request<Course[]>('/api/courses')

export const getCourseMaterials = (courseId: number) =>
  request<Material[]>(`/api/courses/${courseId}/materials`)

export const sendChat = (payload: ChatPayload) =>
  request<ChatReply>('/api/chat', {
    method: 'POST',
    credentials: 'include',
    body: JSON.stringify(payload),
  })

export const adminListCourses = (key: string) =>
  request<Course[]>('/api/admin/courses', {}, key)

export const adminCreateCourse = (
  key: string,
  input: CourseInput
) =>
  request<Course>(
    '/api/admin/courses',
    {
      method: 'POST',
      body: JSON.stringify(input),
    },
    key
  )

export const adminUpdateCourse = (
  key: string,
  id: number,
  input: CourseInput
) =>
  request<Course>(
    `/api/admin/courses/${id}`,
    {
      method: 'PUT',
      body: JSON.stringify(input),
    },
    key
  )

export const adminDeleteCourse = (
  key: string,
  id: number
) =>
  request<void>(
    `/api/admin/courses/${id}`,
    { method: 'DELETE' },
    key
  )

export const adminListMaterials = (
  key: string,
  courseId: number
) =>
  request<Material[]>(
    `/api/admin/courses/${courseId}/materials`,
    {},
    key
  )

export const adminRenameMaterial = (key: string, id: number, title: string) =>
  request<Material>(
    `/api/admin/materials/${id}`,
    {
      method: 'PUT',
      body: JSON.stringify({ title: title.trim() }),
    },
    key
  )

export const adminDeleteMaterial = (
  key: string,
  id: number
) =>
  request<void>(
    `/api/admin/materials/${id}`,
    { method: 'DELETE' },
    key
  )

export function materialFileError(file: File): ApiError | null {
  if (!/\.(pdf|txt)$/i.test(file.name)) {
    return new ApiError(
      'Only PDF and TXT files are supported.',
      400
    )
  }

  if (file.size === 0) {
    return new ApiError(
      'The selected file is empty.',
      400
    )
  }

  if (file.size > 10 * 1024 * 1024) {
    return new ApiError(
      'File size must not exceed 10 MB (10,485,760 bytes).',
      413
    )
  }

  return null
}

export function adminUploadMaterial(
  key: string,
  courseId: number,
  file: File,
  title: string
) {
  const error = materialFileError(file)
  if (error) throw error

  const form = new FormData()

  form.append('file', file)

  if (title.trim()) {
    form.append('title', title.trim())
  }

  return request<Material>(
    `/api/admin/courses/${courseId}/materials`,
    {
      method: 'POST',
      body: form,
    },
    key
  )
}

export type LearnerInput = Pick<Learner, 'name' | 'email'>

export const adminListLearners = (key: string) =>
  request<Learner[]>('/api/admin/learners', {}, key)

export const adminGetLearner = (key: string, id: number) =>
  request<Learner>(`/api/admin/learners/${id}`, {}, key)

export function adminSaveLearner(key: string, id: number | null, input: LearnerInput) {
  const path = id === null ? '/api/admin/learners' : `/api/admin/learners/${id}`
  return request<Learner>(path, {
    method: id === null ? 'POST' : 'PUT',
    body: JSON.stringify({ name: input.name.trim(), email: input.email.trim() }),
  }, key)
}

export const adminDeleteLearner = (key: string, id: number) =>
  request<void>(`/api/admin/learners/${id}`, { method: 'DELETE' }, key)

export const getLearners = () => request<LearnerOption[]>('/api/learners')

const progressPath = (learnerId: number, courseId: number) =>
  `/api/learners/${learnerId}/courses/${courseId}/progress`

export const getProgress = (learnerId: number, courseId: number) =>
  request<MaterialProgress[]>(progressPath(learnerId, courseId))

export const updateProgress = (
  learnerId: number, courseId: number, materialId: number, status: ProgressStatus
) => request<MaterialProgress>(`${progressPath(learnerId, courseId)}/${materialId}`, {
  method: 'PUT',
  body: JSON.stringify({ status }),
})

export const getChatSessions = (learnerId: number) =>
  request<ChatSession[]>(`/api/chat/sessions?learnerId=${learnerId}`, { credentials: 'include' })

export const getChatMessages = (learnerId: number, sessionId: number) =>
  request<HistoryMessage[]>(`/api/chat/sessions/${sessionId}/messages?learnerId=${learnerId}`, {
    credentials: 'include',
  })

export async function getDashboard(learnerId: number) {
  const dashboard = await request<LearnerDashboard>(`/api/learners/${learnerId}/dashboard`)
  if (dashboard.learnerId !== learnerId) {
    throw new ApiError('The dashboard did not match the selected learner. Please retry.', 0)
  }
  return dashboard
}
