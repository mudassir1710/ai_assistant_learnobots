import { Icon } from './Icons'
import type { Course, Material } from '../types'
import { formatSize } from '../lib/format'

interface Props {
  course: Course
  materials: Material[] | null
  materialsError: string | null
  onAsk: (question: string) => void
}

function starters(course: Course, materials: Material[]): string[] {
  const list = [`Give me an overview of ${course.title}`]
  if (materials[0]) list.push(`Explain the main ideas in ${materials[0].title}`)
  list.push(`Quiz me with one question about ${course.title}`)
  return list
}

export function EmptyState({ course, materials, materialsError, onAsk }: Props) {
  return (
    <div className="empty">
      <p className="eyebrow">Course</p>
      <h1>{course.title}</h1>
      {course.description && <p className="empty__lead">{course.description}</p>}

      <section className="empty__section" aria-labelledby="materials-heading">
        <h2 id="materials-heading">Course materials</h2>
        {materials === null && !materialsError && <p className="muted">Loading materials</p>}
        {materialsError && <p className="muted">Materials could not be loaded. {materialsError}</p>}
        {materials && materials.length === 0 && (
          <p className="muted">
            No materials have been uploaded for this course yet. Answers will be general explanations without
            sources.
          </p>
        )}
        {materials && materials.length > 0 && (
          <ul className="material-list">
            {materials.map((m) => (
              <li key={m.id} className="material">
                <Icon name="file" size={18} />
                <div>
                  <div className="material__title">{m.title}</div>
                  <div className="material__meta">
                    {m.fileType.toUpperCase()} · {m.pageCount} {m.pageCount === 1 ? 'page' : 'pages'} ·{' '}
                    {formatSize(m.fileSize)}
                  </div>
                </div>
              </li>
            ))}
          </ul>
        )}
      </section>

      <section className="empty__section" aria-labelledby="starters-heading">
        <h2 id="starters-heading">Ask something</h2>
        <div className="starters">
          {starters(course, materials ?? []).map((q) => (
            <button key={q} type="button" className="starter" onClick={() => onAsk(q)}>
              {q}
            </button>
          ))}
        </div>
      </section>
    </div>
  )
}
