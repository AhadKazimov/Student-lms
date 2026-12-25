import { useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { scoreRetake, tkeys, useSectionRetakes } from '../../api/teacherApi'
import type { ExamRetake } from '../../api/types'
import { ConfirmButton } from '../../components/ConfirmButton'
import { dateTime, num } from '../../lib/format'
import { useNow } from '../../lib/useNow'
import { t } from '../../i18n'

/** Students who take the final exam again: the teacher enters each score once, and the final grade follows. */
export function RetakesToGrade({ sectionId }: { sectionId: number }) {
  const retakes = useSectionRetakes(sectionId)
  if (retakes.isError) return <p className="error" role="alert">{retakes.error.message}</p>
  if (!retakes.data?.length) return null
  return (
    <div className="card">
      <h2>{t('retake.title')}</h2>
      <p className="muted small">{t('retake.teacherNote')}</p>
      <ul className="list">
        {retakes.data.map((r) => <Retake key={r.enrollmentId} r={r} />)}
      </ul>
    </div>
  )
}

function Retake({ r }: { r: ExamRetake }) {
  const queryClient = useQueryClient()
  const now = useNow()
  const [score, setScore] = useState('')
  const save = useMutation({
    mutationFn: () => scoreRetake(r.enrollmentId, Number(score)),
    onSettled: () => {
      queryClient.invalidateQueries({ queryKey: tkeys.retakes(r.courseSectionId) })
      queryClient.invalidateQueries({ queryKey: tkeys.students(r.courseSectionId) })
    },
  })
  const n = Number(score)
  const valid = score.trim() !== '' && n >= 0 && n <= (r.maxPoints ?? 0)
  return (
    <li>
      <strong>{r.studentName}</strong> · {r.assessment} · {dateTime(r.examAt)}, {r.place}
      {r.score != null ? (
        <div>{num(r.score)} / {num(r.maxPoints)} · {t('col.finalGrade')}: <strong>{num(r.finalGrade)} {r.letterGrade}</strong>{' '}
          <span className="muted small">{t('retake.before', { grade: num(r.previousGrade), letter: r.previousLetter ?? '' })}</span></div>
      ) : new Date(r.examAt) > now ? (
        <div className="muted small">{t('retake.enterAfter')}</div>
      ) : (
        <div className="row">
          <label>{t('retake.scoreOf', { max: num(r.maxPoints) })}
            <input type="number" min={0} max={r.maxPoints ?? undefined} step="any" value={score} onChange={(e) => { save.reset(); setScore(e.target.value) }} />
          </label>
          {r.scoreToPass != null && <span className="muted small">{t('retake.toPass', { score: num(r.scoreToPass) })}</span>}
          {valid && <ConfirmButton label={t('retake.save')} about={r.studentName} solid busy={save.isPending} confirmLabel={t('retake.save')}
                                   question={t('retake.saveQ', { score: num(n), name: r.studentName })} onConfirm={() => save.mutate()} />}
        </div>
      )}
      {save.isError && <p className="error" role="alert">{save.error.message}</p>}
    </li>
  )
}
