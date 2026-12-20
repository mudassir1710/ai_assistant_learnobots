import { useEffect, useState } from 'react'
import { getCourses, getDashboard } from '../api'
import { messageOf } from '../lib/format'
import type { Conversation, Course, LearnerDashboard, LearnerOption, ProgressCounts, Recommendation } from '../types'

interface Props {
  onLearn: () => void
  onRecommend: (item: Recommendation) => void
  learner: LearnerOption | null
  conversations: Conversation[]
}

function ProgressRow({ title, counts }: { title: string; counts: ProgressCounts }) {
  return (
    <div className="progress-row">
      <div className="progress-row__title">
        <strong>{title}</strong>
        {counts.completionPercent !== null && <strong>{counts.completionPercent}%</strong>}
      </div>
      {counts.totalMaterials === 0 ? <p className="muted">No materials yet.</p> : (
        <>
          <progress aria-label={title} value={counts.completed} max={counts.totalMaterials} />
          <p className="muted">
            {counts.completed} of {counts.totalMaterials} completed · {counts.inProgress} in progress · {counts.notStarted} not started
          </p>
        </>
      )}
    </div>
  )
}

export function StudyProgress({ dashboard, onRecommend }: {
  dashboard: LearnerDashboard
  onRecommend: Props['onRecommend']
}) {
  const { availableCourses, overall, courses, recommendations } = dashboard
  return (
    <div className="admin__grid study-progress">
      <section className="card">
        <h2>Study recommendations</h2>
        {!overall.totalMaterials ? (
          <p className="muted">Recommendations will appear when course materials are available.</p>
        ) : overall.completed === overall.totalMaterials ? (
          <p className="muted">All current materials completed. You can still review any course.</p>
        ) : (
          <>
            <p className="muted">Start with the course where you’ve completed the fewest materials.</p>
            <ul>
              {recommendations.map((item) => (
                <li key={item.materialId}>
                  <button type="button" className="btn recommendation" onClick={() => onRecommend(item)}>
                    <span>
                      <span className="material__meta">{item.courseTitle}</span>
                      <strong>{item.materialTitle}</strong>
                    </span>
                    <span aria-hidden="true">→</span>
                  </button>
                </li>
              ))}
            </ul>
          </>
        )}
      </section>
      <section className="card" aria-label="Saved material progress">
        <h2>Material progress · {availableCourses} {availableCourses === 1 ? 'course' : 'courses'} available</h2>
        {availableCourses === 0 ? <p className="muted">No courses available yet.</p> : (
          <>
            <ProgressRow title="Overall" counts={overall} />
            {courses.map((course) => (
              <ProgressRow key={course.courseId} title={course.courseTitle} counts={course.progress} />
            ))}
          </>
        )}
      </section>
    </div>
  )
}

export default function DashboardView({ onLearn, onRecommend, learner, conversations }: Props) {
  const learnerId = learner?.id ?? null
  const [data, setData] = useState<LearnerDashboard | Course[] | null>(null)
  const [attempt, setAttempt] = useState(0)
  const [error, setError] = useState<string | null>(null)
  const loading = !data && !error
  const dashboard = data && !Array.isArray(data) && data.learnerId === learnerId ? data : null
  const courses = Array.isArray(data) ? data :
    dashboard?.courses.map((c) => ({ id: c.courseId, title: c.courseTitle })) ?? []

  useEffect(() => {
    let cancelled = false

    const request = learnerId === null ? getCourses() : getDashboard(learnerId)
    request
      .then((result) => {
        if (!cancelled) setData(result)
      })
      .catch((e: unknown) => {
        if (!cancelled) setError(messageOf(e))
      })

    return () => {
      cancelled = true
    }
  }, [learnerId, attempt])

  const messages = conversations.flatMap(
    (conversation) => conversation.messages
  )

  const questions = messages.filter(
    (message) => message.role === 'user'
  ).length

  const answers = messages.filter(
    (message) =>
      message.role === 'assistant' && !message.isError
  )

  const groundedAnswers = answers.filter(
    (message) => message.grounded
  ).length

  const studiedCourses = new Set(
    conversations.map((conversation) => conversation.courseId)
  ).size

  const recentChats = [...conversations]
    .sort((a, b) => b.updatedAt - a.updatedAt)
    .slice(0, 5)

  const stats = [
    ...(!learner ? [{ label: 'Courses available', value: loading || error ? '—' : courses.length }] : []),
    { label: 'Courses explored', value: studiedCourses },
    { label: 'Questions asked', value: questions },
    { label: 'Answers received', value: answers.length },
    { label: 'Saved conversations', value: conversations.length },
    { label: 'Course-based answers', value: groundedAnswers },
  ]

  return (
    <main className="admin dashboard">
      <div className="admin__inner">
        <div className="admin__head">
          <h1>Learner Dashboard</h1>

          <button
            type="button"
            className="btn btn--primary"
            onClick={onLearn}
          >
            Continue learning
          </button>
        </div>

        <p className="muted" style={{ marginBottom: 20 }}>
          {learner
            ? `Showing ${learner.name} (#${learner.id}). Anyone can change demo progress.`
            : 'Showing anonymous activity saved in this browser. Select a demo learner in Learn to see saved progress and recommendations.'}
        </p>

        {loading && (
          <p role="status" className="muted">
            Loading dashboard...
          </p>
        )}

        {error && (
          <div className="notice notice--error" role="alert">
            {error}{' '}
            <button type="button" className="btn" onClick={() => {
              setError(null)
              setAttempt((n) => n + 1)
            }}>Try again</button>
          </div>
        )}

        {dashboard && (
          <StudyProgress dashboard={dashboard} onRecommend={onRecommend} />
        )}

        <h2 className="dashboard__activity">Chat activity in this browser</h2>
        {learner && <p className="muted">Message counts include chats opened during this visit.</p>}
        <section
          aria-label="Chat statistics"
          style={{
            display: 'grid',
            gridTemplateColumns:
              'repeat(auto-fit, minmax(150px, 1fr))',
            gap: 12,
            marginTop: 12,
            marginBottom: 20,
          }}
        >
          {stats.map((stat) => (
            <div className="card" key={stat.label}>
              <p className="muted">{stat.label}</p>

              <strong style={{ fontSize: 30 }}>
                {stat.value}
              </strong>
            </div>
          ))}
        </section>

        <section className="card">
          <h2>Recent conversations</h2>
          {recentChats.length === 0 ? (
            <p className="muted">No conversations yet. Start a conversation to get started.</p>
          ) : (
            <ul className="material-list">
              {recentChats.map((chat) => (
                <li key={chat.id} className="material">
                  <div>
                    <div className="material__title">{chat.title}</div>
                    <div className="material__meta">
                      {courses.find((course) => course.id === chat.courseId)?.title ?? 'Course'}
                      {' | '}
                      {new Date(chat.updatedAt).toLocaleDateString()}
                    </div>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
    </main>
  )
}
