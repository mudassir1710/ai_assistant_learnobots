import { useState } from 'react'
import { Icon } from './Icons'
import { LearnerPicker } from './LearnerPicker'
import type { Conversation, Course, LearnerOption } from '../types'

interface Props {
  isActive: boolean
  learner: LearnerOption | null
  onSelectLearner: (next: LearnerOption | null) => void
  sending: boolean
  historyLoading: boolean
  historyError: string
  retryHistory: () => void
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
    courses,
    loading,
    error,
    selectedId,
    conversations,
    activeConvId,
    open,
  } = props

  const [search, setSearch] = useState('')
  const [chatSearch, setChatSearch] = useState('')

  const query = search.trim().toLowerCase()
  const chatQuery = chatSearch.trim().toLowerCase()

  const filteredCourses = courses.filter((course) =>
    course.title.toLowerCase().includes(query) ||
    (course.description ?? '').toLowerCase().includes(query)
  )

  const filteredConversations = conversations.filter(
    (conversation) =>
      conversation.title.toLowerCase().includes(chatQuery) ||
      conversation.messages.some((message) =>
        message.content.toLowerCase().includes(chatQuery)
      )
  )

  function deleteChat(conversation: Conversation) {
    const confirmed = window.confirm(
      `Delete "${conversation.title}" from your local chat history?`
    )

    if (confirmed) {
      props.onDeleteConv(conversation.id)
    }
  }

  function selectCourse(id: number) {
    setChatSearch('')
    props.onSelectCourse(id)
  }

  return (
    <aside className="sidebar" data-open={open}>
      {props.isActive && (
        <LearnerPicker learner={props.learner} onSelect={props.onSelectLearner} disabled={props.sending} />
      )}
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
          <p className="sidebar__note" role="status">
            Loading courses...
          </p>
        )}

        {error && (
          <p
            className="sidebar__note sidebar__note--error"
            role="alert"
          >
            {error}
          </p>
        )}

        {!loading && !error && courses.length === 0 && (
          <p className="sidebar__note">
            No courses yet. An administrator can add
            one in the Admin tab.
          </p>
        )}

        {!loading &&
          !error &&
          courses.length > 0 &&
          filteredCourses.length === 0 && (
            <p className="sidebar__note" role="status">
              No matching courses found.
            </p>
          )}

        <ul className="sidebar__list">
          {filteredCourses.map((course) => (
            <li key={course.id}>
              <button
                type="button"
                className="sidebar__item"
                aria-current={
                  course.id === selectedId ? 'true' : undefined
                }
                onClick={() => selectCourse(course.id)}
              >
                {course.title}
              </button>
            </li>
          ))}
        </ul>
      </nav>

      {selectedId !== null && (
        <nav
          className="sidebar__block"
          aria-label="Recent chats"
        >
          <h2 className="sidebar__label">
            Recent chats ({conversations.length})
          </h2>

          {props.historyLoading && <p className="sidebar__note" role="status">Loading saved chats…</p>}
          {props.historyError && (
            <div role="alert" className="sidebar__note sidebar__note--error">
              {props.historyError}
              <button type="button" className="btn" onClick={props.retryHistory}>Retry history</button>
            </div>
          )}
          {props.learner && (
            <p className="sidebar__note">Only chats available to this browser are shown.</p>
          )}
          {!props.historyLoading && !props.historyError && conversations.length === 0 && (
            <p className="sidebar__note">
              No conversations yet. Start a new chat
              to begin learning.
            </p>
          )}

          {conversations.length > 0 && (
            <input
              type="search"
              className="input"
              placeholder="Search conversations..."
              aria-label="Search conversations"
              value={chatSearch}
              onChange={(e) => setChatSearch(e.target.value)}
              style={{ width: '100%', marginBottom: 12 }}
            />
          )}

          {conversations.length > 0 &&
            filteredConversations.length === 0 && (
              <p className="sidebar__note" role="status">
                No matching conversations found.
              </p>
            )}

          {chatQuery && filteredConversations.length > 0 && (
            <p className="sidebar__note" role="status">
              {filteredConversations.length} matching{' '}
              {filteredConversations.length === 1
                ? 'conversation'
                : 'conversations'}
            </p>
          )}

          <ul className="sidebar__list">
            {filteredConversations.map((conversation) => (
              <li key={conversation.id} className="conv">
                <button
                  type="button"
                  className="sidebar__item"
                  aria-current={
                    conversation.id === activeConvId
                      ? 'true'
                      : undefined
                  }
                  onClick={() =>
                    props.onOpenConv(conversation.id)
                  }
                >
                  {conversation.title}
                </button>

                {!props.learner && (
                  <button
                    type="button"
                    className="icon-btn conv__delete"
                    aria-label={`Delete chat: ${conversation.title}`}
                    onClick={() => deleteChat(conversation)}
                  >
                    <Icon name="close" size={14} />
                  </button>
                )}
              </li>
            ))}
          </ul>
        </nav>
      )}
    </aside>
  )
}