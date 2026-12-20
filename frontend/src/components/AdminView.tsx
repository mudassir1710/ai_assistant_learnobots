import { useEffect, useEffectEvent, useState } from 'react'
import type { FormEvent } from 'react'
import { Icon } from './Icons'
import {
  ApiError,
  adminCreateCourse,
  adminDeleteCourse,
  adminDeleteMaterial,
  adminListCourses,
  adminListMaterials,
  adminRenameMaterial,
  adminUpdateCourse,
  adminUploadMaterial,
  materialFileError,
} from '../api'
import { formatDate, formatSize, messageOf } from '../lib/format'
import { clearAdminKey, getAdminKey, setAdminKey } from '../storage'
import type { Course, LearnerOption, Material } from '../types'
import LearnerAdmin from './LearnerAdmin'

type Notice = { kind: 'ok' | 'error'; text: string } | null

interface Props {
  onLearnerChange: (id: number, learner: LearnerOption | null) => void
}

export default function AdminView({ onLearnerChange }: Props) {
  const [showLearners, setShowLearners] = useState(false)
  const [adminKey, setKey] = useState<string>(() => getAdminKey())
  const [keyInput, setKeyInput] = useState('')
  const [unlocked, setUnlocked] = useState(false)
  const [checking, setChecking] = useState<boolean>(() => getAdminKey() !== '')
  const [busy, setBusy] = useState(false)
  const [notice, setNotice] = useState<Notice>(null)

  const [courses, setCourses] = useState<Course[]>([])
  const [selectedId, setSelectedId] = useState<number | null>(null)
  const [materials, setMaterials] = useState<Material[] | null>(null)

  const [newTitle, setNewTitle] = useState('')
  const [newDesc, setNewDesc] = useState('')
  const [editId, setEditId] = useState<number | null>(null)
  const [editTitle, setEditTitle] = useState('')
  const [editDesc, setEditDesc] = useState('')
  const [confirmCourse, setConfirmCourse] = useState<number | null>(null)
  const [confirmMaterial, setConfirmMaterial] = useState<number | null>(null)

  const [file, setFile] = useState<File | null>(null)
  const [fileTitle, setFileTitle] = useState('')
  const [fileInputKey, setFileInputKey] = useState(0)
  const [uploading, setUploading] = useState(false)
  const [renaming, setRenaming] = useState<{ id: number; title: string } | null>(null)
  const fileError = file ? materialFileError(file)?.message : null

  function clearFile() {
    setFile(null)
    setFileTitle('')
    setFileInputKey((k) => k + 1)
  }

  function selectCourse(id: number | null) {
    if (id === selectedId) return
    setSelectedId(id)
    setMaterials(null)
    setConfirmMaterial(null)
    setRenaming(null)
    clearFile()
  }

  useEffect(() => {
    const stored = getAdminKey()
    if (!stored) return
    let cancelled = false
    adminListCourses(stored)
      .then((list) => {
        if (cancelled) return
        setCourses(list)
        setSelectedId(list[0]?.id ?? null)
        setUnlocked(true)
      })
      .catch(() => {
        if (cancelled) return
        clearAdminKey()
        setKey('')
      })
      .finally(() => {
        if (!cancelled) setChecking(false)
      })
    return () => {
      cancelled = true
    }
  }, [])

  function lock(message?: string) {
    clearAdminKey()
    setKey('')
    setUnlocked(false)
    setShowLearners(false)
    setCourses([])
    setSelectedId(null)
    setMaterials(null)
    setConfirmMaterial(null)
    setRenaming(null)
    clearFile()
    setNotice(message ? { kind: 'error', text: message } : null)
  }

  function handleError(e: unknown) {
    if (e instanceof ApiError && e.status === 401) {
      lock('The admin key was not accepted. Enter it again.')
    } else {
      setNotice({ kind: 'error', text: messageOf(e) })
    }
  }

  const onMaterialsError = useEffectEvent(handleError)

  useEffect(() => {
    if (!unlocked || selectedId === null) return
    let cancelled = false
    adminListMaterials(adminKey, selectedId)
      .then((list) => {
        if (!cancelled) setMaterials(list)
      })
      .catch((e: unknown) => {
        if (cancelled) return
        setMaterials([])
        onMaterialsError(e)
      })
    return () => {
      cancelled = true
    }
  }, [unlocked, selectedId, adminKey])

  async function run(action: () => Promise<void>, okText?: string) {
    setBusy(true)
    setNotice(null)
    try {
      await action()
      if (okText) setNotice({ kind: 'ok', text: okText })
    } catch (e) {
      handleError(e)
    } finally {
      setBusy(false)
    }
  }

  async function unlock(e: FormEvent) {
    e.preventDefault()
    const candidate = keyInput.trim()
    if (!candidate) return
    setBusy(true)
    setNotice(null)
    try {
      const list = await adminListCourses(candidate)
      setAdminKey(candidate)
      setKey(candidate)
      setCourses(list)
      selectCourse(list[0]?.id ?? null)
      setUnlocked(true)
      setKeyInput('')
    } catch (err) {
      setNotice({ kind: 'error', text: messageOf(err) })
    } finally {
      setBusy(false)
    }
  }

  function addCourse(e: FormEvent) {
    e.preventDefault()
    if (!newTitle.trim()) return
    void run(async () => {
      const created = await adminCreateCourse(adminKey, { title: newTitle, description: newDesc })
      setCourses((list) => [...list, created])
      selectCourse(created.id)
      setNewTitle('')
      setNewDesc('')
    }, 'Course added.')
  }

  function startEdit(c: Course) {
    setEditId(c.id)
    setEditTitle(c.title)
    setEditDesc(c.description)
    setConfirmCourse(null)
  }

  function saveEdit(e: FormEvent) {
    e.preventDefault()
    if (editId === null) return
    const id = editId
    void run(async () => {
      const updated = await adminUpdateCourse(adminKey, id, { title: editTitle, description: editDesc })
      setCourses((list) => list.map((c) => (c.id === updated.id ? updated : c)))
      setEditId(null)
    }, 'Course updated.')
  }

  function removeCourse(id: number) {
    void run(async () => {
      await adminDeleteCourse(adminKey, id)
      const rest = courses.filter((c) => c.id !== id)
      setCourses(rest)
      if (selectedId === id) selectCourse(rest[0]?.id ?? null)
      setConfirmCourse(null)
    }, 'Course and its materials, progress and chats were deleted.')
  }

  function upload(e: FormEvent) {
    e.preventDefault()
    if (busy || !file || fileError || materials === null || selectedId === null) return
    const target = selectedId
    const chosen = file
    setUploading(true)
    void run(async () => {
      const created = await adminUploadMaterial(adminKey, target, chosen, fileTitle)
      setMaterials((list) => list && [...list, created])
      clearFile()
      setNotice(created.indexingFailed
        ? { kind: 'error', text: 'Material saved, but indexing failed. It is not searchable. Retry by uploading a new copy.' }
        : { kind: 'ok', text: 'Material uploaded and indexed for search.' })
    }).finally(() => setUploading(false))
  }

  function renameMaterial(e: FormEvent) {
    e.preventDefault()
    if (busy || !renaming?.title.trim()) return
    const { id, title } = renaming
    void run(async () => {
      const updated = await adminRenameMaterial(adminKey, id, title)
      setMaterials((list) => list && list.map((m) => m.id === id ? updated : m))
      setRenaming(null)
    }, 'Material renamed.')
  }

  function removeMaterial(id: number) {
    void run(async () => {
      await adminDeleteMaterial(adminKey, id)
      setMaterials((list) => list && list.filter((m) => m.id !== id))
      setConfirmMaterial(null)
    }, 'Material deleted.')
  }

  if (checking) {
    return (
      <div className="admin">
        <p className="muted">Checking the saved admin key</p>
      </div>
    )
  }

  if (!unlocked) {
    return (
      <div className="admin">
        <form className="card lock" onSubmit={unlock}>
          <h2>Administration</h2>
          <p>Enter the admin key to manage courses, materials and learners.</p>
          <div className="field">
            <label htmlFor="admin-key">Admin key</label>
            <input
              id="admin-key"
              className="input"
              type="password"
              autoComplete="off"
              value={keyInput}
              onChange={(e) => setKeyInput(e.target.value)}
            />
          </div>
          {notice && (
            <div className={`notice notice--${notice.kind}`} role="alert">
              {notice.text}
            </div>
          )}
          <div className="form-row" style={{ marginTop: 12 }}>
            <button type="submit" className="btn btn--primary" disabled={busy || !keyInput.trim()}>
              <Icon name="lock" />
              Unlock
            </button>
          </div>
        </form>
      </div>
    )
  }

  const selected = courses.find((c) => c.id === selectedId) ?? null

  return (
    <div className="admin">
      <div className="admin__inner">
        <div className="admin__head">
          <h1>Administration</h1>
          <button type="button" className="btn" disabled={busy} onClick={() => lock()}>
            <Icon name="lock" />
            Lock
          </button>
        </div>

        {notice && (
          <div className={`notice notice--${notice.kind}`} role={notice.kind === 'error' ? 'alert' : 'status'} style={{ marginBottom: 16 }}>
            {notice.text}
          </div>
        )}

        <nav className="form-row learner-tabs" aria-label="Administration sections">
          <button type="button" className="btn" aria-pressed={!showLearners} disabled={busy}
            onClick={() => { setShowLearners(false); setNotice(null) }}>Courses &amp; materials</button>
          <button type="button" className="btn" aria-pressed={showLearners} disabled={busy}
            onClick={() => { setShowLearners(true); setNotice(null) }}>Learners</button>
        </nav>
        {showLearners && (
          <LearnerAdmin adminKey={adminKey} busy={busy} run={run} onError={handleError} onChange={onLearnerChange} />
        )}
        <div className="admin__grid" hidden={showLearners}>
          <section className="card" aria-labelledby="courses-heading">
            <h2 id="courses-heading">Courses</h2>

            <form onSubmit={addCourse} style={{ marginBottom: 14 }}>
              <div className="field">
                <label htmlFor="new-title">Title</label>
                <input id="new-title" className="input" value={newTitle} maxLength={255} onChange={(e) => setNewTitle(e.target.value)} />
              </div>
              <div className="field">
                <label htmlFor="new-desc">Description</label>
                <input id="new-desc" className="input" value={newDesc} maxLength={255} onChange={(e) => setNewDesc(e.target.value)} />
              </div>
              <button type="submit" className="btn btn--primary" disabled={busy || !newTitle.trim()}>
                <Icon name="plus" />
                Add course
              </button>
            </form>

            {courses.length === 0 && <p className="muted">There are no courses yet.</p>}

            <ul>
              {courses.map((c) => (
                <li key={c.id} className="course-row" data-selected={c.id === selectedId}>
                  {editId === c.id ? (
                    <form onSubmit={saveEdit}>
                      <div className="field">
                        <label htmlFor={`edit-title-${c.id}`}>Title</label>
                        <input id={`edit-title-${c.id}`} className="input" value={editTitle} maxLength={255} onChange={(e) => setEditTitle(e.target.value)} />
                      </div>
                      <div className="field">
                        <label htmlFor={`edit-desc-${c.id}`}>Description</label>
                        <input id={`edit-desc-${c.id}`} className="input" value={editDesc} maxLength={255} onChange={(e) => setEditDesc(e.target.value)} />
                      </div>
                      <div className="form-row">
                        <button type="submit" className="btn btn--primary btn--small" disabled={busy || !editTitle.trim()}>
                          Save
                        </button>
                        <button type="button" className="btn btn--small" onClick={() => setEditId(null)}>
                          Cancel
                        </button>
                      </div>
                    </form>
                  ) : (
                    <>
                      <div className="course-row__main">
                        <button type="button" className="course-pick" disabled={busy} onClick={() => selectCourse(c.id)}>
                          <strong>{c.title}</strong>
                          <span>{c.description || 'No description'}</span>
                        </button>
                        <div className="row-actions">
                          <button type="button" className="icon-btn" aria-label={`Edit ${c.title}`} onClick={() => startEdit(c)}>
                            <Icon name="edit" />
                          </button>
                          <button
                            type="button"
                            className="icon-btn"
                            aria-label={`Delete ${c.title}`}
                            onClick={() => setConfirmCourse(c.id)}
                          >
                            <Icon name="trash" />
                          </button>
                        </div>
                      </div>
                      {confirmCourse === c.id && (
                        <div className="confirm" role="alert">
                          <span>Delete this course with all its materials, progress and chats?</span>
                          <button type="button" className="btn btn--danger btn--small" disabled={busy} onClick={() => removeCourse(c.id)}>
                            Delete
                          </button>
                          <button type="button" className="btn btn--small" onClick={() => setConfirmCourse(null)}>
                            Cancel
                          </button>
                        </div>
                      )}
                    </>
                  )}
                </li>
              ))}
            </ul>
          </section>

          <section className="card" aria-labelledby="materials-heading">
            <h2 id="materials-heading">{selected ? `Materials: ${selected.title}` : 'Materials'}</h2>

            {!selected && <p className="muted">Select a course to manage its materials.</p>}

            {selected && (
              <>
                <form onSubmit={upload} style={{ marginBottom: 16 }}>
                  <p className="hint">PDF or UTF-8 TXT, up to 10 MB (10,485,760 bytes) and 1,000,000 characters. PDFs need selectable text.</p>
                  <div className="field">
                    <label htmlFor="file">File</label>
                    <input
                      key={fileInputKey}
                      id="file"
                      className="input"
                      type="file"
                      disabled={busy}
                      aria-invalid={Boolean(fileError)}
                      aria-describedby={fileError ? "upload-error" : undefined}
                      accept=".pdf,.txt,application/pdf,text/plain"
                      onChange={(e) => setFile(e.target.files?.[0] ?? null)}
                    />
                  </div>
                  {file && (
                    <div style={{ marginBottom: 12 }}>
                      <p className="muted">Selected: {file.name} ({formatSize(file.size)})</p>
                      {fileError && <p id="upload-error" className="notice notice--error" role="alert">{fileError}</p>}
                      <button type="button" className="btn btn--small" disabled={busy} onClick={clearFile}>Clear file</button>
                    </div>
                  )}
                  <div className="field">
                    <label htmlFor="file-title">Title (optional, defaults to the file name)</label>
                    <input id="file-title" className="input" disabled={busy} value={fileTitle} maxLength={255} onChange={(e) => setFileTitle(e.target.value)} />
                  </div>
                  <button type="submit" className="btn btn--primary" disabled={busy || materials === null || !file || Boolean(fileError)}>
                    <Icon name="upload" />
                    {uploading ? 'Uploading...' : 'Upload'}
                  </button>
                  {uploading && <p className="muted" role="status">Uploading and indexing your document...</p>}
                </form>

                {materials === null ? (
                  <p className="muted" role="status">Loading materials...</p>
                ) : materials.length === 0 ? (
                  <p className="muted">No materials uploaded for this course yet.</p>
                ) : (
                  <div className="table-wrap">
                    <table className="table">
                      <thead>
                        <tr>
                          <th>Title</th>
                          <th>Type</th>
                          <th>Pages</th>
                          <th>Size</th>
                          <th>Added</th>
                          <th>
                            <span className="sr-only">Actions</span>
                          </th>
                        </tr>
                      </thead>
                      <tbody>
                        {materials.map((m) => (
                          <tr key={m.id}>
                            <td>
                              {renaming?.id === m.id ? (
                                <form onSubmit={renameMaterial}>
                                  <input
                                    className="input"
                                    aria-label="Material title"
                                    value={renaming.title}
                                    maxLength={255}
                                    disabled={busy}
                                    onChange={(e) => setRenaming({ id: m.id, title: e.target.value })}
                                  />
                                  <div className="form-row">
                                    <button type="submit" className="btn btn--primary btn--small" disabled={busy || !renaming.title.trim()}>
                                      Save
                                    </button>
                                    <button type="button" className="btn btn--small" disabled={busy} onClick={() => setRenaming(null)}>
                                      Cancel
                                    </button>
                                  </div>
                                </form>
                              ) : m.title}
                              {m.indexingFailed && <p className="muted">Indexing failed. Not searchable.</p>}
                            </td>
                            <td>{m.fileType.toUpperCase()}</td>
                            <td>{m.pageCount}</td>
                            <td>{formatSize(m.fileSize)}</td>
                            <td>{formatDate(m.uploadedAt)}</td>
                            <td>
                              {renaming?.id === m.id ? null : confirmMaterial === m.id ? (
                                <div className="confirm" role="alert">
                                  <button type="button" className="btn btn--danger btn--small" disabled={busy} onClick={() => removeMaterial(m.id)}>
                                    Delete
                                  </button>
                                  <button type="button" className="btn btn--small" onClick={() => setConfirmMaterial(null)}>
                                    Cancel
                                  </button>
                                </div>
                              ) : (
                                <div className="row-actions">
                                  <button
                                    type="button"
                                    className="icon-btn"
                                    aria-label={`Rename ${m.title}`}
                                    disabled={busy}
                                    onClick={() => {
                                      setConfirmMaterial(null)
                                      setRenaming({ id: m.id, title: m.title })
                                    }}
                                  >
                                    <Icon name="edit" />
                                  </button>
                                  <button
                                    type="button"
                                    className="icon-btn"
                                    aria-label={`Delete ${m.title}`}
                                    disabled={busy}
                                    onClick={() => {
                                      setRenaming(null)
                                      setConfirmMaterial(m.id)
                                    }}
                                  >
                                    <Icon name="trash" />
                                  </button>
                                </div>
                              )}
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </>
            )}
          </section>
        </div>
      </div>
    </div>
  )
}
