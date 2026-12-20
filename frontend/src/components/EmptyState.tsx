import { useEffect, useState } from 'react'
import { getCourseMaterials } from '../api'
import { Icon } from './Icons'
import type { Course, Material } from '../types'
import { formatSize, messageOf } from '../lib/format'

interface Props {
  course: Course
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

export function EmptyState({ course, onAsk }: Props) {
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

            <ul className="material-list">
              {materials.map((material) => (
                <li key={material.id} className="material">
                  <Icon name="file" size={18} />

                  <div>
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
                  </div>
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
