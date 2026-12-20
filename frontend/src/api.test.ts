import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { adminListCourses, adminRenameMaterial, adminUploadMaterial, getCourses, sendChat } from './api'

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
