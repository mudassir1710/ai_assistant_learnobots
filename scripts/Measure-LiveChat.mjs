// Opt-in only. The local server owns the provider key. Never print its session cookie or error body.
import { performance } from 'node:perf_hooks'

const [flag, course, learner, material] = process.argv.slice(2)
const [courseId, learnerId, materialId] = [course, learner, material].map(Number)
if (flag !== '--approved-live' || ![courseId, learnerId, materialId].every(id => Number.isSafeInteger(id) && id > 0)) {
  throw Error('See the demo runbook for approval, the isolated server and synthetic fixture IDs.')
}

const times = []
let cookie
async function api(path, body) {
  const headers = { Origin: 'http://localhost:5173' }
  if (body) headers['Content-Type'] = 'application/json'
  if (cookie && path.startsWith('/chat')) headers.Cookie = cookie
  const start = performance.now()
  const response = await fetch('http://localhost:18080/api' + path, {
    method: body ? 'POST' : 'GET', headers, body: JSON.stringify(body),
    redirect: 'error', signal: AbortSignal.timeout(80000),
  })
  const result = await response.text()
  const elapsed = performance.now() - start
  if (!response.ok) throw Error('HTTP ' + response.status + ' after ' + elapsed.toFixed(1) + ' ms')
  if (body) {
    times.push(elapsed)
    console.log('Turn', times.length, elapsed.toFixed(1), 'ms')
    cookie ??= response.headers.get('set-cookie')?.split(';')[0]
    if (!cookie) throw Error('Missing browser session cookie')
  }
  return JSON.parse(result)
}

function check(condition, message) {
  if (!condition) throw Error(message)
}
async function verify() {
  const courses = await api('/courses')
  const learners = await api('/learners')
  const files = await api('/courses/' + courseId + '/materials')
  check(courses.some(c => c.id === courseId && c.title === 'Sprint Loop Lab'), 'Check course ID')
  check(learners.some(l => l.id === learnerId && l.name === 'Demo Finch'), 'Check synthetic learner ID')
  check(files.length === 1 && files[0].id === materialId && files[0].title === 'Finch Notes'
    && files[0].fileType === 'txt' && files[0].indexingFailed === false, 'Check the indexed TXT fixture')
  const ask = (message, sessionId = null) => api('/chat', { courseId, learnerId, message, sessionId })
  const first = await ask('How many times does the Finch loop print a star?')
  check(Number.isSafeInteger(first.sessionId) && first.grounded === true && first.sources.length === 1
    && first.sources[0].resourceId === materialId && first.sources[0].title === 'Finch Notes'
    && first.sources[0].page === 1 && /\b(three|3)\b/i.test(first.answer), 'Check grounded answer and page')
  const next = await ask('What does that Finch loop print each time?', first.sessionId)
  check(next.sessionId === first.sessionId && /\bstar\b|\*/i.test(next.answer), 'Check continuation')
  const other = await ask('What is the capital of Japan?')
  check(other.sessionId !== first.sessionId && other.grounded === false && other.sources.length === 0
    && /\bTokyo\b/i.test(other.answer), 'Check general response')
  const sessions = await api('/chat/sessions?learnerId=' + learnerId)
  check([first, other].every(r => sessions.some(s => s.id === r.sessionId && s.courseId === courseId)),
    'Learner session list mismatch')
  const rows = await api('/chat/sessions/' + first.sessionId + '/messages?learnerId=' + learnerId)
  check(rows.length === 4 && rows[1].content === first.answer && rows[3].content === next.answer,
    'Saved learner history mismatch')
  console.log('PASS grounded answer, source, continuation, general answer and learner history')
}

try {
  await verify()
} finally {
  cookie = undefined
  if (times.length) {
    times.sort((a, b) => a - b)
    const n = times.length
    const median = (times[Math.floor((n - 1) / 2)] + times[Math.floor(n / 2)]) / 2
    const within = times.filter(ms => ms <= 10000).length
    console.log('HTTP successes', n, 'of 3, median ms', median.toFixed(1),
      'range ms', times[0].toFixed(1), 'to', times[n - 1].toFixed(1),
      'within 10 s', (100 * within / n).toFixed(1) + '%')
    if (within !== n) process.exitCode = 1
  }
}
