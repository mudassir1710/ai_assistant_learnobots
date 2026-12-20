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
  id: string
  sessionId: number | null
  readOnly?: boolean
  courseId: number
  title: string
  updatedAt: number
  messages: ChatMsg[]
}
