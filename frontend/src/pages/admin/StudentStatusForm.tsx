import { useState, type FormEvent } from 'react'
import { admin, useWrite } from '../../api/adminApi'
import type { StudentDetail } from '../../api/adminTypes'
import { FormError } from '../../components/FormError'
import { label } from '../../lib/format'
import { t } from '../../i18n'

const STATUSES = ['ACTIVE', 'ON_LEAVE', 'GRADUATED', 'WITHDRAWN']

/** Staff set where the student stands. Everyone but active students is kept out of new courses. */
export function StudentStatusForm({ student }: { student: StudentDetail }) {
  const now = student.status ?? 'ACTIVE'
  const [picked, setPicked] = useState<string | null>(null)
  const value = picked ?? now
  const save = useWrite((status: string) => ({
    method: 'POST', path: admin(`/students/${student.studentId}/status`), body: { status },
  }))

  return (
    <>
      <form className="filters" onSubmit={(e: FormEvent) => {
        e.preventDefault()
        if (value !== now && !save.isPending) save.mutate(value, { onSuccess: () => setPicked(null) })
      }}>
        <label>
          {t('person.changeStatus')}
          <select value={value} onChange={(e) => { save.reset(); setPicked(e.target.value) }}>
            {STATUSES.map((s) => <option key={s} value={s}>{label(s)}</option>)}
          </select>
        </label>
        {value !== now && <button type="submit" disabled={save.isPending}>{t('common.save')}</button>}
      </form>
      {value !== now && value !== 'ACTIVE' && <p className="muted small">{t('person.statusHint')}</p>}
      <FormError error={save.error} />
    </>
  )
}
