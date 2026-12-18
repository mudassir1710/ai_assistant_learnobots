import { useState } from 'react'
import { Icon } from './Icons'
import type { Conversation, Course } from '../types'

interface Props {
  courses: Course[]
  loading: boolean
  error: string | null
  selectedId: number | null
  conversations: Conversation[]
  activeConvId: string | null
  open: boolean
  onSelectCourse: (id: number) => void
  onNewChat: () => void
  onOpenConv: (id: string) => void
  onDeleteConv: (id: string) => void
}

export function Sidebar(props: Props) {
  const {
    courses, loading, error, selectedId,
    conversations, activeConvId, open
  } = props

  const [search, setSearch] = useState('')

  const query = search.trim().toLowerCase()

  const filteredCourses = courses.filter((course) =>
    course.title.toLowerCase().includes(query) ||
    course.description.toLowerCase().includes(query)
  )

  return (
    <aside className="sidebar" data-open={open}>
      <div className="sidebar__block">
        <button
          type="button"
          className="btn btn--primary btn--block"
          onClick={props.onNewChat}
          disabled={selectedId === null}
        >
          <Icon name="plus" />
          New chat
        </button>
      </div>

      <nav className="sidebar__block" aria-label="Courses">
        <h2 className="sidebar__label">Courses</h2>

        {courses.length > 0 && (
          <input
            type="search"
            className="input"
            placeholder="Search courses..."
            aria-label="Search courses"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            style={{ width: '100%', marginBottom: 12 }}
          />
        )}

        {loading && (
          <p className="sidebar__note">Loading courses</p>
        )}

        {error && (
          <p className="sidebar__note sidebar__note--error">
            {error}
          </p>
        )}

        {!loading && !error && courses.length === 0 && (
          <p className="sidebar__note">
            No courses yet. An administrator can add one in the Admin tab.
          </p>
        )}

        {!loading && !error &&
          courses.length > 0 &&
          filteredCourses.length === 0 && (
            <p className="sidebar__note" role="status">
              No matching courses found.
            </p>
          )}

        <ul className="sidebar__list">
          {filteredCourses.map((c) => (
            <li key={c.id}>
              <button
                type="button"
                className="sidebar__item"
                aria-current={c.id === selectedId ? 'true' : undefined}
                onClick={() => props.onSelectCourse(c.id)}
              >
                {c.title}
              </button>
            </li>
          ))}
        </ul>
      </nav>

      {conversations.length > 0 && (
        <nav className="sidebar__block" aria-label="Recent chats">
          <h2 className="sidebar__label">Recent chats</h2>

          <ul className="sidebar__list">
            {conversations.map((c) => (
              <li key={c.id} className="conv">
                <button
                  type="button"
                  className="sidebar__item"
                  aria-current={c.id === activeConvId ? 'true' : undefined}
                  onClick={() => props.onOpenConv(c.id)}
                >
                  {c.title}
                </button>

                <button
                  type="button"
                  className="icon-btn conv__delete"
                  aria-label={`Delete chat: ${c.title}`}
                  onClick={() => props.onDeleteConv(c.id)}
                >
                  <Icon name="close" size={14} />
                </button>
              </li>
            ))}
          </ul>
        </nav>
      )}
    </aside>
  )
}