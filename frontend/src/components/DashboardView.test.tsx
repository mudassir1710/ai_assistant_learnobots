import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, it, vi } from 'vitest'
import type { LearnerDashboard, ProgressCounts } from '../types'
import DashboardView, { StudyProgress } from './DashboardView'

const empty: ProgressCounts = {
  totalMaterials: 0, completed: 0, inProgress: 0, notStarted: 0, completionPercent: null,
}

function render(overall: ProgressCounts, courses: LearnerDashboard['courses']) {
  const recommendations = overall.completed === overall.totalMaterials ? [] :
    [1, 2, 3].map((id) => ({ courseId: 4, courseTitle: 'Java', materialId: id, materialTitle: 'Notes ' + id }))
  return renderToStaticMarkup(<StudyProgress onRecommend={vi.fn()} dashboard={{
    learnerId: 7, availableCourses: courses.length, overall, courses, recommendations,
  }} />)
}

describe('Learner dashboard display', () => {
  it('shows persisted counts, accessible progress bars and three material choices', () => {
    const counts = { completed: 1, inProgress: 1, notStarted: 2, totalMaterials: 4, completionPercent: 25 }
    const html = render(counts, [
      { courseId: 4, courseTitle: 'Java', progress: counts },
      { courseId: 5, courseTitle: 'Design', progress: empty },
    ])
    expect(html).toContain('2 courses available')
    expect(html).toContain('1 of 4 completed · 1 in progress · 2 not started')
    expect(html).toContain('25%')
    expect(html.match(/<progress /g)).toHaveLength(2)
    expect(html).toContain('No materials yet')
    expect(html.match(/<button /g)).toHaveLength(3)
    expect(html).toContain('Notes 3')
  })

  it('does not report completion for an empty catalog', () => {
    const html = render(empty, [])
    expect(html).toContain('No courses available')
    expect(html).not.toMatch(/%|All current materials completed|<button/)
  })

  it('distinguishes completed study from an empty catalog', () => {
    const counts = { ...empty, totalMaterials: 1, completed: 1, completionPercent: 100 }
    const html = render(counts, [{ courseId: 4, courseTitle: 'Java', progress: counts }])
    expect(html).toContain('All current materials completed')
    expect(html).toContain('100%')
    expect(html).not.toContain('<button')
  })

  it('keeps anonymous activity separate and shows loading before data arrives', () => {
    const html = renderToStaticMarkup(<DashboardView learner={null} conversations={[]}
      onLearn={vi.fn()} onRecommend={vi.fn()} />)
    expect(html).toContain('Loading dashboard')
    expect(html).toContain('Select a demo learner')
    expect(html).toContain('Chat activity in this browser')
    expect(html).not.toContain('Saved material progress')
  })
})
