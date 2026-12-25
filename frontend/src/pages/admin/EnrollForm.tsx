import { useState, type FormEvent } from 'react'
import { admin, useWrite, type Option } from '../../api/adminApi'
import { FormError } from '../../components/FormError'
import { SearchPicker } from '../../components/SearchPicker'
import { t } from '../../i18n'

/** Puts a student into a section: on a section's page you pick the student, on a student's page the section. */
export function EnrollForm(props: { sectionId: number } | { studentId: number }) {
  const [picked, setPicked] = useState<Option | null>(null)
  const [done, setDone] = useState<string | null>(null)
  const pickStudent = 'sectionId' in props
  const enroll = useWrite(({ o, anyway }: { o: Option; anyway: boolean }) => ({
    method: 'POST',
    path: admin(`/course-sections/${pickStudent ? props.sectionId : o.id}/enrollments`),
    body: { studentId: pickStudent ? o.id : props.studentId, ...(anyway && { anyway }) },
  }))

  function submit(anyway: boolean) {
    if (!picked) return
    enroll.mutate({ o: picked, anyway }, {
      onSuccess: () => {
        setDone(pickStudent ? t('asp.studentEnrolled', { name: picked.label }) : t('asp.enrolledIn', { name: picked.label }))
        setPicked(null)
      },
    })
  }

  return (
    <>
      <form className="filters" onSubmit={(e: FormEvent) => { e.preventDefault(); submit(false) }}>
        {/* A fresh picker after each student, with an empty search box. */}
        <SearchPicker key={done ?? ''} kind={pickStudent ? 'student' : 'section'}
                      label={t(pickStudent ? 'asp.enrollStudent' : 'person.enrollIn')}
                      value={picked?.id ?? null} selectedLabel={picked?.label}
                      onChange={(o) => { enroll.reset(); setDone(null); setPicked(o) }} />
        {picked && <button type="submit" disabled={enroll.isPending}>{t('enroll.enroll')}</button>}
      </form>
      <FormError error={enroll.error} onAnyway={enroll.isPending ? undefined : () => submit(true)} anywayLabel={t('asp.enrollAnyway')} />
      {done && <p className="ok-text" role="status">{done}</p>}
    </>
  )
}
