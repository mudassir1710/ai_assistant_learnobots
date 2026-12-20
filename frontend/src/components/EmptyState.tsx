import { useEffect, useRef, useState } from 'react'
import { getCourseMaterials, getProgress, updateProgress } from '../api'
import { Icon } from './Icons'
import type { Course, Material, MaterialProgress, ProgressStatus } from '../types'
import { formatSize, messageOf } from '../lib/format'

interface Props {
  course: Course
  learnerId: number | null
  targetId: number | null
  onSavingChange: (saving: boolean) => void
  onAsk: (question: string) => void
}

function starters(course: Course, materials: Material[]): string[] {
  const questions = [
    `Give me an overview of ${course.title}`,
    `Explain the key concepts of ${course.title} in simple terms`,
    `Quiz me with one question about ${course.title}`,
    `Help me prepare for an exam in ${course.title}`,
    `Create a short revision guide for ${course.title}`,
  ]

  if (materials[0]) {
    questions.push(
      `Summarize the main ideas in ${materials[0].title}`
    )
  }

  return questions
}

const progressLabels: Record<ProgressStatus, string> = {
  NOT_STARTED: 'Not started',
  IN_PROGRESS: 'In progress',
  COMPLETED: 'Completed',
}

function savedAt(progress?: MaterialProgress) {
  if (!progress?.updatedAt) return null
  return `Saved ${new Date(progress.updatedAt).toLocaleString()}`
}

export function EmptyState({ course, learnerId, targetId, onSavingChange, onAsk }: Props) {
  const target = useRef<HTMLLIElement>(null)
  const [progress, setProgress] = useState<Map<number, MaterialProgress> | null>(null)
  const [progressError, setProgressError] = useState('')
  const [saving, setSaving] = useState<number | null>(null)
  const [attempt, setAttempt] = useState(0)
  const [materials, setMaterials] = useState<Material[] | null>(null)
  const [materialsError, setMaterialsError] = useState<string | null>(null)

  useEffect(() => {
    let cancelled = false
    getCourseMaterials(course.id)
      .then((list) => {
        if (!cancelled) setMaterials(list)
      })
      .catch((e: unknown) => {
        if (!cancelled) setMaterialsError(messageOf(e))
      })

    return () => {
      cancelled = true
    }
  }, [course.id])


  useEffect(() => {
    if (learnerId === null) return
    let cancelled = false
    getProgress(learnerId, course.id).then((rows) => {
      if (cancelled) return
      setProgress(new Map(rows.filter((row) => row.learnerId === learnerId && row.courseId === course.id)
        .map((row) => [row.materialId, row])))
    }).catch((e: unknown) => {
      if (!cancelled) setProgressError(messageOf(e))
    })
    return () => { cancelled = true }
  }, [learnerId, course.id, attempt])

  useEffect(() => {
    if (targetId === null || !materials) return
    target.current?.focus({ preventScroll: true })
    target.current?.scrollIntoView({ block: 'center' })
  }, [targetId, materials])

  async function changeStatus(materialId: number, status: ProgressStatus) {
    if (learnerId === null || !progress || saving !== null) return
    onSavingChange(true)
    setSaving(materialId)
    setProgressError('')
    try {
      const saved = await updateProgress(learnerId, course.id, materialId, status)
      if (saved.learnerId !== learnerId || saved.courseId !== course.id || saved.materialId !== materialId) {
        throw new Error('Could not confirm the progress update.')
      }
      setProgress(new Map(progress).set(materialId, saved))
    } catch (e) {
      setProgressError(messageOf(e))
    } finally {
      onSavingChange(false)
      setSaving(null)
    }
  }

  const materialCount = materials?.length ?? 0

  return (
    <div className="empty">
      <p className="eyebrow">Your AI learning assistant</p>

      <h1>Welcome to {course.title}</h1>

      {course.description && (
        <p className="empty__lead">
          {course.description}
        </p>
      )}

      <p className="empty__lead">
        Ask questions, revise important concepts,
        practise for exams and explore your course materials.
      </p>

      <section
        className="empty__section"
        aria-labelledby="materials-heading"
      >
        <h2 id="materials-heading">Course materials</h2>

        {materials === null && !materialsError && (
          <p className="muted" role="status">
            Loading available course materials...
          </p>
        )}

        {materialsError && (
          <div className="notice notice--error" role="alert">
            Materials could not be loaded. {materialsError}
          </div>
        )}

        {targetId !== null && materials && !materials.some((m) => m.id === targetId) && (
          <p className="notice notice--error" role="alert">
            That material is no longer available. Return to the dashboard for updated recommendations.
          </p>
        )}

        {materials && materialCount === 0 && (
          <p className="muted">
            No course materials are available yet.
            You can still ask questions, but answers
            may be based on general knowledge.
          </p>
        )}

        {materials && materialCount > 0 && (
          <>
            <p className="muted">
              {materialCount}{' '}
              {materialCount === 1 ? 'document' : 'documents'}
              {' available for learning.'}
            </p>

            {learnerId === null ? (
              <p className="muted">Select a demo learner in the course menu to track progress.</p>
            ) : progressError ? (
              <div className="notice notice--error" role="alert">
                {progressError}{' '}
                <button type="button" className="btn" onClick={() => {
                  setProgressError('')
                  setProgress(null)
                  setAttempt((n) => n + 1)
                }}>Reload progress</button>
              </div>
            ) : !progress ? (
              <p role="status" className="muted">Loading progress…</p>
            ) : (
              <p className="muted">Changes save automatically. Open New chat to return to these controls.</p>
            )}

            <ul className="material-list">
              {materials.map((material) => (
                <li key={material.id} className="material" data-recommended={material.id === targetId}
                  ref={material.id === targetId ? target : undefined}
                  tabIndex={material.id === targetId ? -1 : undefined}>
                  <Icon name="file" size={18} />

                  <div className="material__details">
                    <div className="material__title">
                      {material.title}
                    </div>

                    <div className="material__meta">
                      {material.fileType.toUpperCase()}
                      {' | '}
                      {material.pageCount}{' '}
                      {material.pageCount === 1
                        ? 'page'
                        : 'pages'}
                      {' | '}
                      {formatSize(material.fileSize)}
                    </div>
                    {material.indexingFailed && <p className="muted">This material is not searchable yet.</p>}
                  </div>
                  {learnerId !== null && progress && (
                    <div className="progress-control">
                      <select className="input" aria-label={`Progress for ${material.title}`}
                        value={progress.get(material.id)?.status ?? 'NOT_STARTED'}
                        onChange={(e) => void changeStatus(material.id, e.target.value as ProgressStatus)}
                        disabled={saving !== null}>
                        {Object.entries(progressLabels).map(([value, label]) => (
                          <option key={value} value={value}>{label}</option>
                        ))}
                      </select>
                      <div className="material__meta" role="status">
                        {saving === material.id ? 'Saving…' : savedAt(progress.get(material.id))}
                      </div>
                    </div>
                  )}
                </li>
              ))}
            </ul>
          </>
        )}
      </section>

      <section
        className="empty__section"
        aria-labelledby="starters-heading"
      >
        <h2 id="starters-heading">
          Suggested study questions
        </h2>

        <p className="muted">
          Choose a question below or type your own.
        </p>

        <div className="starters">
          {starters(course, materials ?? []).map((question) => (
            <button
              key={question}
              type="button"
              className="starter"
              onClick={() => onAsk(question)}
            >
              {question}
            </button>
          ))}
        </div>
      </section>

      <section className="empty__section">
        <h2>Study tip</h2>

        <p className="muted">
          Ask specific questions for more useful answers.
          Review the provided sources and compare AI
          explanations with your original course notes.
        </p>
      </section>
    </div>
  )
}
