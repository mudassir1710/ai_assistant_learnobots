import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import {
  adminDeleteLearner, adminGetLearner, adminListCourses, adminListLearners, adminRenameMaterial,
  adminSaveLearner, adminUploadMaterial, getChatMessages, getChatSessions, getCourses,
  getDashboard, getLearners, getProgress, sendChat, updateProgress,
} from './api'

const fetchMock = vi.fn<typeof fetch>()
const payload = { courseId: 1, learnerId: null, message: 'Hello', sessionId: null }

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal('window', { setTimeout, clearTimeout })
  vi.stubGlobal('fetch', fetchMock)
})

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('Learner dashboard', () => {
  it('reads a fresh, scoped dashboard without an administrator key or chat credentials', async () => {
    const before = { learnerId: 7, overall: { completed: 0 } }
    const after = { learnerId: 7, overall: { completed: 1 } }
    fetchMock.mockResolvedValueOnce(Response.json(before)).mockResolvedValueOnce(Response.json(after))
    await expect(getDashboard(7)).resolves.toEqual(before)
    await expect(getDashboard(7)).resolves.toEqual(after)
    for (const [url, init] of fetchMock.mock.calls) {
      expect(String(url)).toMatch(/\/api\/learners\/7\/dashboard$/)
      expect(new Headers(init?.headers).has('X-Admin-Key')).toBe(false)
      expect(init?.credentials).toBeUndefined()
    }
  })

  it('rejects a response for another learner', async () => {
    fetchMock.mockResolvedValueOnce(Response.json({ learnerId: 9 }))
    await expect(getDashboard(7)).rejects.toThrow('did not match the selected learner')
  })

  it.each([404, 500])('reports %i without silently substituting another profile', async (status) => {
    fetchMock.mockResolvedValueOnce(Response.json({}, { status }))
    await expect(getDashboard(7)).rejects.toMatchObject({ status })
    expect(fetchMock).toHaveBeenCalledTimes(1)
  })
})

describe('Browser chat ownership', () => {
  it('uses browser credentials for new chats and follow-ups with the existing JSON contract', async () => {
    const reply = { sessionId: 3, answer: 'Hello', sources: [], grounded: false }
    fetchMock.mockImplementation(async () => Response.json(reply))
    await sendChat(payload)
    await sendChat({ ...payload, sessionId: 3 })

    expect(fetchMock).toHaveBeenCalledTimes(2)
    for (const [index, [url, init]] of fetchMock.mock.calls.entries()) {
      expect(String(url)).toMatch(/\/api\/chat$/)
      expect(init?.credentials).toBe('include')
      expect(init?.method).toBe('POST')
      const headers = new Headers(init?.headers)
      expect(headers.get('Content-Type')).toBe('application/json')
      expect(headers.has('Cookie')).toBe(false)
      expect(headers.has('X-Admin-Key')).toBe(false)
      expect(JSON.parse(String(init?.body))).toEqual({ ...payload, sessionId: index === 0 ? null : 3 })
    }
  })

  it('propagates a denied continuation once without retrying as a new session', async () => {
    fetchMock.mockResolvedValueOnce(Response.json({ error: 'Chat unavailable' }, { status: 403 }))
    await expect(sendChat({ ...payload, sessionId: 3 })).rejects.toMatchObject({
      status: 403, message: 'Chat unavailable',
    })
    expect(fetchMock).toHaveBeenCalledTimes(1)
  })

  it('keeps public and admin requests separate from chat credentials', async () => {
    fetchMock.mockImplementation(async () => Response.json([]))
    await getCourses()
    await adminListCourses('synthetic')
    const [, publicRequest] = fetchMock.mock.calls[0]
    const [, adminRequest] = fetchMock.mock.calls[1]
    expect(publicRequest?.credentials).toBeUndefined()
    expect(adminRequest?.credentials).toBeUndefined()
    expect(new Headers(publicRequest?.headers).has('X-Admin-Key')).toBe(false)
    expect(new Headers(adminRequest?.headers).get('X-Admin-Key')).toBe('synthetic')
  })
})

describe('API errors and deadlines', () => {
  it.each([
    [400, 'Message must not be empty.'],
    [404, 'The requested resource could not be found.'],
    [404, 'Course not found.'],
    [429, 'Too many requests. Please wait a moment and try again.'],
    [503, 'The AI service is unavailable right now.'],
  ] as const)('preserves the safe chat message for %i', async (status, error) => {
    fetchMock.mockResolvedValueOnce(Response.json({ error }, { status }))
    await expect(sendChat(payload)).rejects.toMatchObject({ status, message: error })
  })

  it('allows time for a second Groq call while keeping ordinary requests short', async () => {
    const timer = vi.spyOn(window, 'setTimeout')
    fetchMock.mockImplementation(async () => Response.json({}))
    await sendChat(payload)
    expect(timer).toHaveBeenLastCalledWith(expect.any(Function), 80_000)
    await getCourses()
    expect(timer).toHaveBeenLastCalledWith(expect.any(Function), 30_000)
    timer.mockRestore()
  })

  it.each([401, 429, 500, 503])('does not display untrusted server details for %i', async (status) => {
    fetchMock.mockResolvedValueOnce(Response.json({ error: 'private diagnostic' }, { status }))
    await expect(sendChat(payload)).rejects.toMatchObject({
      status, message: expect.not.stringContaining('private diagnostic'),
    })
  })

  it('maps an aborted request to a timeout without retrying', async () => {
    vi.useFakeTimers()
    try {
      vi.stubGlobal('window', { setTimeout, clearTimeout })
      fetchMock.mockImplementation((_, init) => new Promise((_, reject) => {
        init?.signal?.addEventListener('abort', () => reject(new Error('aborted')))
      }))
      const result = expect(sendChat(payload)).rejects.toMatchObject({ status: 408 })
      await vi.advanceTimersByTimeAsync(70_000)
      expect(fetchMock.mock.calls[0][1]?.signal?.aborted).toBe(false)
      await vi.advanceTimersByTimeAsync(10_000)
      await result
      expect(fetchMock).toHaveBeenCalledTimes(1)
    } finally {
      vi.useRealTimers()
    }
  })
})

describe('Material administration', () => {
  it('renames the selected material using only the admin key and trimmed title', async () => {
    const material = { id: 7, courseId: 1, title: 'Revised' }
    fetchMock.mockResolvedValueOnce(Response.json(material))
    await expect(adminRenameMaterial('synthetic', 7, '  Revised  ')).resolves.toEqual(material)
    const [url, init] = fetchMock.mock.calls[0]
    expect(String(url)).toMatch(/\/api\/admin\/materials\/7$/)
    expect(init?.method).toBe('PUT')
    expect(init?.credentials).toBeUndefined()
    expect(new Headers(init?.headers).get('X-Admin-Key')).toBe('synthetic')
    expect(JSON.parse(String(init?.body))).toEqual({ title: 'Revised' })
  })

  it('keeps rejected renames visible to the caller without retrying', async () => {
    fetchMock.mockResolvedValueOnce(Response.json({}, { status: 401 }))
    await expect(adminRenameMaterial('synthetic', 7, 'Notes')).rejects.toMatchObject({ status: 401 })
    expect(fetchMock).toHaveBeenCalledTimes(1)
  })

  it('enforces the same upload byte limit as the server', async () => {
    const upload = (file: File) => adminUploadMaterial('synthetic', 1, file, '')
    expect(() => upload(new File([], 'a.txt'))).toThrow(/empty/)
    expect(() => upload(new File(['x'], 'a.csv'))).toThrow(/PDF and TXT/)
    expect(() => upload(new File([new Uint8Array(10_485_761)], 'a.pdf'))).toThrow(/10 MB/)
    expect(fetchMock).not.toHaveBeenCalled()
    fetchMock.mockResolvedValueOnce(Response.json({}, { status: 201 }))
    await upload(new File([new Uint8Array(10_485_760)], 'a.PDF'))
    const [, init] = fetchMock.mock.calls[0]
    expect(init?.body).toBeInstanceOf(FormData)
    expect(new Headers(init?.headers).has('Content-Type')).toBe(false)
  })
})

describe('Learner management and study activity', () => {
  it('uses the protected CRUD routes with explicit fields and no chat credentials', async () => {
    const input = { name: '  Demo  ', email: ' demo@example.test ', id: 13, createdAt: 'invalid' }
    fetchMock.mockImplementation(async () => Response.json({}))
    await adminListLearners('key')
    await adminGetLearner('key', 7)
    await adminSaveLearner('key', null, input)
    await adminSaveLearner('key', 7, input)
    await adminDeleteLearner('key', 7)
    expect(fetchMock.mock.calls.map(([url, init]) => [String(url).split('/api/')[1], init?.method ?? 'GET']))
      .toEqual([
        ['admin/learners', 'GET'], ['admin/learners/7', 'GET'], ['admin/learners', 'POST'],
        ['admin/learners/7', 'PUT'], ['admin/learners/7', 'DELETE'],
      ])
    for (const [, init] of fetchMock.mock.calls) {
      expect(new Headers(init?.headers).get('X-Admin-Key')).toBe('key')
      expect(init?.credentials).toBeUndefined()
      if (init?.body) {
        expect(JSON.parse(String(init.body))).toEqual({ name: 'Demo', email: 'demo@example.test' })
      }
    }
  })

  it.each([401, 409])('maps rejected learner writes without leaking diagnostics (%i)', async (status) => {
    fetchMock.mockResolvedValueOnce(Response.json({ error: 'private diagnostic' }, { status }))
    await expect(adminSaveLearner('key', null, { name: 'Demo', email: 'demo@example.test' }))
      .rejects.toMatchObject({
        status, message: status === 409 ? 'A learner with that email already exists.' : expect.stringContaining('admin key'),
      })
    expect(fetchMock).toHaveBeenCalledTimes(1)
  })

  it('requests public names and course progress without an admin key', async () => {
    fetchMock.mockImplementation(async () => Response.json([]))
    await getLearners()
    await getProgress(9, 4)
    expect(String(fetchMock.mock.calls[0][0])).toMatch(/\/api\/learners$/)
    expect(String(fetchMock.mock.calls[1][0])).toMatch(/\/api\/learners\/9\/courses\/4\/progress$/)
    for (const [, init] of fetchMock.mock.calls) {
      expect(new Headers(init?.headers).has('X-Admin-Key')).toBe(false)
      expect(init?.credentials).toBeUndefined()
    }
  })

  it.each(['NOT_STARTED', 'IN_PROGRESS', 'COMPLETED'] as const)('updates one scoped material to %s', async (status) => {
    const row = { learnerId: 7, courseId: 2, materialId: 11, status, updatedAt: '2026-12-20T10:00:00' }
    fetchMock.mockResolvedValueOnce(Response.json(row))
    await expect(updateProgress(7, 2, 11, status)).resolves.toEqual(row)
    const [url, init] = fetchMock.mock.calls[0]
    expect(String(url)).toMatch(/\/api\/learners\/7\/courses\/2\/progress\/11$/)
    expect(init?.method).toBe('PUT')
    expect(JSON.parse(String(init?.body))).toEqual({ status })
    expect(new Headers(init?.headers).has('X-Admin-Key')).toBe(false)
    expect(init?.credentials).toBeUndefined()
  })

  it('reports a rejected relationship without retrying or changing the learner', async () => {
    fetchMock.mockResolvedValueOnce(Response.json({}, { status: 404 }))
    await expect(updateProgress(7, 3, 11, 'COMPLETED')).rejects.toMatchObject({ status: 404 })
    expect(fetchMock).toHaveBeenCalledTimes(1)
  })

  it('sends the learner on new chats and continuations and scopes credentialed history reads', async () => {
    fetchMock.mockImplementation(async () => Response.json([]))
    await sendChat({ ...payload, learnerId: 7 })
    await sendChat({ ...payload, learnerId: 7, sessionId: 21 })
    await getChatSessions(7)
    await getChatMessages(7, 21)
    const calls = fetchMock.mock.calls
    expect(JSON.parse(String(calls[0][1]?.body))).toEqual({ ...payload, learnerId: 7 })
    expect(JSON.parse(String(calls[1][1]?.body))).toEqual({ ...payload, learnerId: 7, sessionId: 21 })
    expect(String(calls[2][0])).toContain('/api/chat/sessions?learnerId=7')
    expect(String(calls[3][0])).toContain('/api/chat/sessions/21/messages?learnerId=7')
    for (const [, init] of calls) {
      expect(init?.credentials).toBe('include')
      expect(new Headers(init?.headers).has('X-Admin-Key')).toBe(false)
    }
  })

  it('does not retry forbidden history with another learner or anonymously', async () => {
    fetchMock.mockResolvedValueOnce(Response.json({}, { status: 403 }))
    await expect(getChatMessages(7, 21)).rejects.toMatchObject({ status: 403 })
    expect(fetchMock).toHaveBeenCalledTimes(1)
  })
})
