/** Whether someone with this status is a student of the university now: active (or not set), or on leave. */
export const isEnrolledStatus = (status: string | null | undefined): boolean => !status || status === 'ACTIVE' || status === 'ON_LEAVE'
