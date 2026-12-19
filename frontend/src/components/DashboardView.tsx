import { useEffect, useState } from 'react'
import { getCourses } from '../api'
import { loadConversations } from '../storage'
import { messageOf } from '../lib/format'
import type { Course, Conversation } from '../types'

interface Props {
  isActive: boolean
  onLearn: () => void
}

export default function DashboardView({
  isActive,
  onLearn,
}: Props) {
  const [courses, setCourses] = useState<Course[]>([])
  const [conversations, setConversations] =
    useState<Conversation[]>([])

  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    if (!isActive) return

    let cancelled = false

    setLoading(true)
    setError(null)
    setConversations(loadConversations())

    getCourses()
      .then((list) => {
        if (!cancelled) setCourses(list)
      })
      .catch((e: unknown) => {
        if (!cancelled) setError(messageOf(e))
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })

    return () => {
      cancelled = true
    }
  }, [isActive])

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
    { label: 'Courses available', value: loading || error ? '—' : courses.length },
    { label: 'Courses explored', value: studiedCourses },
    { label: 'Questions asked', value: questions },
    { label: 'Answers received', value: answers.length },
    { label: 'Saved conversations', value: conversations.length },
    { label: 'Course-based answers', value: groundedAnswers },
  ]

  return (
    <div className="admin">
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
          Review your learning activity and discover
          opportunities to improve your study habits.
        </p>

        {loading && (
          <p role="status" className="muted">
            Loading dashboard...
          </p>
        )}

        {error && (
          <div className="notice notice--error" role="alert">
            {error}
          </div>
        )}

        <section
          aria-label="Learning statistics"
          style={{
            display: 'grid',
            gridTemplateColumns:
              'repeat(auto-fit, minmax(150px, 1fr))',
            gap: 12,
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

        <div className="admin__grid">
          <section className="card">
            <h2>Recent learning activity</h2>

            {recentChats.length === 0 ? (
              <p className="muted">
                No learning activity yet.
                Start a conversation to get started.
              </p>
            ) : (
              <ul className="material-list">
                {recentChats.map((chat) => (
                  <li key={chat.id} className="material">
                    <div>
                      <div className="material__title">
                        {chat.title}
                      </div>

                      <div className="material__meta">
                        {courses.find(
                          (course) => course.id === chat.courseId
                        )?.title ?? 'Course'}
                        {' | '}
                        {new Date(
                          chat.updatedAt
                        ).toLocaleDateString()}
                      </div>
                    </div>
                  </li>
                ))}
              </ul>
            )}
          </section>

          <section className="card">
            <h2>Study recommendations</h2>

            <ul className="material-list">
              {questions === 0 && (
                <li className="material">
                  Start by asking a question about
                  one of your courses.
                </li>
              )}

              {questions > 0 && (
                <li className="material">
                  Review your previous conversations
                  and practise explaining key concepts.
                </li>
              )}

              {!loading && !error &&
                courses.some(
                  (course) => !conversations.some(
                    (chat) => chat.courseId === course.id
                  )
                ) && (
                  <li className="material">
                    Explore a course you have not
                    studied in this browser yet.
                  </li>
                )}

              <li className="material">
                Test your understanding by asking
                LearnOBots to generate practice questions.
              </li>

              <li className="material">
                Compare AI answers with your
                original course materials.
              </li>
            </ul>
          </section>
        </div>

        <p className="muted" style={{ marginTop: 20 }}>
          Activity statistics are based on conversations
          saved in this browser. Recommendations are
          generated using simple study rules, not
          academic grades or server-side progress records.
        </p>
      </div>
    </div>
  )
}