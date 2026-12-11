// Shapes of the backend's JSON responses used by the app.

export type Role = 'ADMIN' | 'TEACHER' | 'STUDENT'

export interface LoginResponse {
  token: string
  email: string
  role: Role
}

/** GET /api/account/me */
export interface Me {
  id: number
  firstName: string
  lastName: string
  email: string
  role: Role
  studentId: number | null
  teacherId: number | null
}
