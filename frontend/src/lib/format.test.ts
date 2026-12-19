import { describe, expect, it } from 'vitest'
import {
  messageOf,
  uid,
  formatSize,
  formatDate,
  sourceKey,
  sourceLabel,
} from './format'

describe('Error message formatting', () => {
  it('returns the original error message', () => {
    expect(messageOf(new Error('Connection failed')))
      .toBe('Connection failed')
  })

  it('returns a fallback for unknown errors', () => {
    expect(messageOf(null))
      .toBe('Something went wrong. Please try again.')
  })
})

describe('Unique identifiers', () => {
  it('generates a non-empty identifier', () => {
    expect(uid().length).toBeGreaterThan(0)
  })
})

describe('File size formatting', () => {
  it('formats bytes correctly', () => {
    expect(formatSize(500)).toBe('500 B')
  })

  it('formats kilobytes correctly', () => {
    expect(formatSize(2048)).toBe('2 KB')
  })

  it('formats megabytes correctly', () => {
    expect(formatSize(1048576)).toBe('1.0 MB')
  })

  it('handles empty files', () => {
    expect(formatSize(0)).toBe('0 B')
  })
})

describe('Date formatting', () => {
  it('handles invalid dates', () => {
    expect(formatDate('invalid')).toBe('')
  })

  it('formats a valid date', () => {
    expect(formatDate('2026-12-19T12:00:00'))
      .toContain('2026')
  })
})

describe('Source references', () => {
  const source = {
    resourceId: 1,
    title: 'Software Engineering',
    page: 5,
  }

  it('creates a source identifier', () => {
    expect(sourceKey(source)).toBe('1:5')
  })

  it('handles sources without page numbers', () => {
    expect(sourceKey({ ...source, page: null }))
      .toBe('1:0')
  })

  it('includes the page in the source label', () => {
    expect(sourceLabel(source))
      .toBe('Software Engineering \u00b7 p. 5')
  })

  it('handles whole-document references', () => {
    expect(sourceLabel({ ...source, page: null }))
      .toBe('Software Engineering')
  })
})
