// Run after npm run build. Only the local production bundle is served.
import { execFile } from 'node:child_process'
import { readFileSync } from 'node:fs'
import { createServer } from 'node:http'
import { promisify } from 'node:util'

function exerciseDashboard() {
  const courses = [{ id: 1, title: 'Design' }, { id: 2, title: 'Java' }]
  const learners = [{ id: 7, name: 'Alpha' }, { id: 9, name: 'Beta' }]
  const notes = { id: 12, courseId: 2, title: 'Loops', fileType: 'txt', pageCount: 1, fileSize: 10 }
  const completed = new Set()
  const pause = (ms) => new Promise((resolve) => setTimeout(resolve, ms))
  let fail = true
  let delay = false
  window.fetch = async (url, options) => {
    const path = new URL(url, location.href).pathname
    const id = Number(path.split('/')[3])
    const ok = (data) => Response.json(data)
    if (path === '/api/health') return ok({ status: 'ok' })
    if (path === '/api/courses') return ok(courses)
    if (path === '/api/learners') return ok(learners)
    if (path === '/api/chat/sessions') return ok([])
    if (path.endsWith('/materials')) return ok(id === 2 ? [notes] : [])
    if (path.includes('/progress')) {
      if (path.includes('/courses/1/')) return ok([])
      if (options.method === 'PUT') {
        await pause(300)
        if (JSON.parse(options.body).status === 'COMPLETED') completed.add(id)
      }
      const row = { learnerId: id, courseId: 2, materialId: 12, status: completed.has(id) ? 'COMPLETED' : 'NOT_STARTED' }
      return ok(options.method === 'PUT' ? row : [row])
    }
    if (path.endsWith('/dashboard')) {
      if (fail) {
        fail = false
        return Response.json({}, { status: 500 })
      }
      if (delay) {
        delay = false
        await pause(500)
      }
      const done = Number(completed.has(id))
      const empty = { totalMaterials: 0, completed: 0, inProgress: 0, notStarted: 0, completionPercent: null }
      const overall = { ...empty, totalMaterials: 1, completed: done, notStarted: 1 - done, completionPercent: done * 100 }
      return ok({
        learnerId: id, overall, availableCourses: 2,
        courses: courses.map((c) => ({ courseId: c.id, courseTitle: c.title, progress: c.id === 2 ? overall : empty })),
        recommendations: done ? [] : [{ courseId: 2, courseTitle: 'Java', materialId: 12, materialTitle: 'Loops' }],
      })
    }
    throw Error('Unexpected request ' + path)
  }

  const find = (selector) => document.querySelector(selector)
  const text = (value) => document.body.innerText.includes(value)
  async function wait(check, label) {
    for (let i = 0; i < 100; i++) {
      if (check()) return
      await pause(20)
    }
    throw Error(label)
  }
  const see = (value) => wait(() => text(value), value)
  const tab = (index) => document.querySelectorAll('.tab')[index].click()
  async function change(selector, value) {
    await wait(() => find(selector + ' option[value="' + value + '"]'), selector)
    const select = find(selector)
    select.value = value
    select.dispatchEvent(new Event('change', { bubbles: true }))
    await pause(20)
  }
  async function run() {
    await change('#learner-picker', '7')
    await see('Welcome to Design')
    tab(1)
    await see('Try again')
    find('.dashboard [role="alert"] button').click()
    await see('Loops')
    if (find('.dashboard').scrollWidth > innerWidth) throw Error('Dashboard overflow')
    find('.recommendation').click()
    await see('Welcome to Java')
    await wait(() => document.activeElement.dataset.recommended === 'true', 'Material focus')
    await change('.progress-control select', 'COMPLETED')
    tab(1)
    await see('Saving progress')
    await see('All current materials completed')
    tab(0)
    await see('Welcome to Java')
    delay = true
    tab(1)
    await see('Loading dashboard')
    tab(0)
    await change('#learner-picker', '9')
    await see('Beta (#9)')
    tab(1)
    await see('Showing Beta')
    await see('Loops')
    await pause(600)
    if (text('Alpha') || text('100%') || !text('1 not started')) throw Error('Stale learner data')
  }
  window.addEventListener('load', () => run().then(
    () => { document.title = 'Passed' },
    (error) => { document.title = String(error) },
  ))
}

const index = readFileSync('dist/index.html', 'utf8')
  .replace('</head>', '<script>(' + exerciseDashboard.toString() + ')()</script></head>')
const server = createServer((req, res) => {
  res.setHeader('Content-Security-Policy', "default-src 'self'; connect-src 'none'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'")
  if (req.url === '/') return res.setHeader('Content-Type', 'text/html; charset=utf-8').end(index)
  if (!/^\/assets\/[\w.-]+\.(js|css)$/.test(req.url)) return res.writeHead(404).end()
  res.setHeader('Content-Type', req.url.endsWith('.js') ? 'text/javascript' : 'text/css')
  res.end(readFileSync('dist' + req.url))
})
await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve))
try {
  const chrome = process.env.CHROME_PATH || 'C:/Program Files/Google/Chrome/Application/chrome.exe'
  const { stdout } = await promisify(execFile)(chrome, [
    '--headless', '--disable-background-networking', '--disable-sync', '--no-first-run',
    '--dump-dom', '--virtual-time-budget=10000', '--window-size=375,740',
    'http://127.0.0.1:' + server.address().port,
  ], { windowsHide: true, timeout: 30000 })
  const result = stdout.match(/<title>(.*?)<\/title>/)?.[1]
  if (result !== 'Passed') throw Error('Dashboard browser check failed at ' + result)
  console.log('PASS dashboard retry, navigation, pending update, completion and learner switching')
} finally {
  server.close()
}
