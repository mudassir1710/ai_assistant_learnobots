export interface Course {
  id: number
  title: string
  description: string
}

export interface Material {
  id: number
  courseId: number
  title: string
  fileType: string
  fileSize: number
  pageCount: number
  indexingFailed: boolean
  uploadedAt: string
}

export interface SourceRef {
  resourceId: number
  title: string
  page: number | null
}

export interface ChatReply {
  sessionId: number | null
  answer: string
  grounded: boolean
  sources: SourceRef[]
}

export interface ChatMsg {
  id: string
  role: 'user' | 'assistant'
  content: string
  grounded?: boolean
  sources?: SourceRef[]
  isError?: boolean
}

export interface Conversation {
  learnerId?: number | null
  id: string
  sessionId: number | null
  readOnly?: boolean
  courseId: number
  title: string
  updatedAt: number
  messages: ChatMsg[]
}

export interface LearnerOption {
  id: number
  name: string
}

export interface Learner extends LearnerOption {
  email: string
  createdAt: string
}

export type ProgressStatus = 'NOT_STARTED' | 'IN_PROGRESS' | 'COMPLETED'

export interface MaterialProgress {
  learnerId: number
  courseId: number
  materialId: number
  status: ProgressStatus
  updatedAt: string | null
}

export interface ChatSession {
  id: number
  courseId: number
  createdAt: string
}

export interface HistoryMessage {
  id: number
  role: 'student' | 'assistant'
  content: string
  grounded: boolean
  createdAt: string
}

export interface ProgressCounts {
  totalMaterials: number
  completed: number
  inProgress: number
  notStarted: number
  completionPercent: number | null
}

export interface Recommendation {
  materialId: number
  materialTitle: string
  courseId: number
  courseTitle: string
}

export interface LearnerDashboard {
  learnerId: number
  availableCourses: number
  overall: ProgressCounts
  courses: { courseId: number; courseTitle: string; progress: ProgressCounts }[]
  recommendations: Recommendation[]
}
