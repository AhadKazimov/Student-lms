import { useState, type FormEvent } from 'react'
import { useSearchParams } from 'react-router'
import { admin, usePrograms, useProgramPlan, useWrite, type Option } from '../../api/adminApi'
import type { CourseList, Season, StudyPlan } from '../../api/types'
import { ConfirmButton } from '../../components/ConfirmButton'
import { QueryState } from '../../components/QueryState'
import { SearchPicker } from '../../components/SearchPicker'
import { t, tn, type Key } from '../../i18n'
import { named } from '../../lib/named'
import { termName } from '../../lib/termName'

const YEARS = [1, 2, 3, 4, 5, 6, 7, 8]
const SEASONS: Season[] = ['FALL', 'SPRING', 'SUMMER']

/** Each program's plan: which courses in which term, and the lists students choose from. */
export function StudyPlansPage() {
  const [params, setParams] = useSearchParams()
  const programs = usePrograms()
  const id = Number(params.get('program')) || null
  return (
    <section>
      <h1>{t('menu.studyPlans')}</h1>
      <p className="muted small">{t('plans.about')}</p>
      <QueryState query={programs} empty={(d) => d.length === 0}>
        {(list) => (
          <div className="filters">
            <label>
              {t('person.specialization')}
              <select value={id ?? ''} onChange={(e) => setParams(e.target.value ? { program: e.target.value } : {}, { replace: true })}>
                <option value="">{t('form.choose')}</option>
                {list.map((p) => <option key={p.id} value={p.id}>{p.name} ({p.credits > 0 ? tn('common.credits', p.credits) : t('plans.noPlan')})</option>)}
              </select>
            </label>
          </div>
        )}
      </QueryState>
      {id !== null && <Plan key={id} id={id} />}
    </section>
  )
}

function Plan({ id }: { id: number }) {
  const plan = useProgramPlan(id)
  const remove = useWrite((path: string) => ({ method: 'DELETE', path: admin(path) }))
  return (
    <QueryState query={plan}>
      {(p) => (
        <>
          <p>{tn('common.credits', p.totalCredits)}</p>
          {remove.isError && <p className="error" role="alert">{remove.error.message}</p>}
          <AddLine plan={p} />
          {p.terms.length === 0 && <p className="muted">{t('plans.empty')}</p>}
          <div className="plan-terms">
            {p.terms.map((term) => (
              <article key={`${term.year}${term.season}`} className="card" aria-label={termName(term)}>
                <div className="row-between"><h2 className="sub">{termName(term)}</h2><span className="muted small">{tn('common.credits', term.credits)}</span></div>
                <ul className="list plain">
                  {term.items.map((i) => {
                    const name = i.course ? i.course.courseCode : i.listName ?? ''
                    return (
                      <li key={i.id} className="row-between">
                        <span>{i.course ? <><strong>{i.course.courseCode}</strong> {i.course.courseName}</> : t('plan.choose', { list: name })}
                          <span className="muted small"> · {tn('common.credits', i.credits)}</span>
                          {!!i.course?.prerequisites?.length && <span className="muted small"> · {t('prereq.requires', { list: i.course.prerequisites.join(', ') })}</span>}</span>
                        <ConfirmButton label={t('plans.remove')} about={name} danger question={t('plans.removeQ', { name })} confirmLabel={t('plans.remove')}
                                       busy={remove.isPending} onConfirm={() => remove.mutate(`/study-plan-items/${i.id}`)} />
                      </li>
                    )
                  })}
                </ul>
              </article>
            ))}
          </div>
          <h2>{t('plan.electives')}</h2>
          <AddList id={id} />
          <div className="stack">
            {p.lists.map((l) => <ListCard key={l.id} list={l} onRemove={(path) => remove.mutate(path)} busy={remove.isPending} />)}
          </div>
        </>
      )}
    </QueryState>
  )
}

/** Adds a course or a choice from a list. The term stays, so a whole term is quick to fill in. */
function AddLine({ plan }: { plan: StudyPlan }) {
  const [year, setYear] = useState(1)
  const [season, setSeason] = useState<Season>('FALL')
  const [listId, setListId] = useState('')
  const [credits, setCredits] = useState('3')
  const [course, setCourse] = useState<Option | null>(null)
  const [added, setAdded] = useState(0)
  const add = useWrite((v: { courseId: number | null }) => ({
    method: 'POST', path: admin(`/study-plans/${plan.programId}/items`),
    body: v.courseId ? { year, season, courseId: v.courseId } : { year, season, listId: Number(listId), credits: Number(credits) },
  }))
  function submit(e: FormEvent) {
    e.preventDefault()
    if (!listId && !course) return
    add.mutate({ courseId: listId ? null : course!.id }, { onSuccess: () => { setCourse(null); setAdded((n) => n + 1) } })
  }
  return (
    <form className="card" onSubmit={submit} aria-label={t('plans.addLine')}>
      <h2 className="sub">{t('plans.addLine')}</h2>
      <div className="filters">
        <label>{t('plans.year')}
          <select value={year} onChange={(e) => setYear(Number(e.target.value))}>{YEARS.map((y) => <option key={y}>{y}</option>)}</select>
        </label>
        <label>{t('plans.season')}
          <select value={season} onChange={(e) => setSeason(e.target.value as Season)}>
            {SEASONS.map((s) => <option key={s} value={s}>{t(`plan.${s}` as Key)}</option>)}
          </select>
        </label>
        <label>{t('plans.what')}
          <select value={listId} onChange={(e) => { add.reset(); setListId(e.target.value) }}>
            <option value="">{t('plans.fixed')}</option>
            {plan.lists.map((l) => <option key={l.id} value={l.id}>{t('plan.choose', { list: l.name })}</option>)}
          </select>
        </label>
        {listId ? (
          <label>{t('col.credits')}<input type="number" min={1} max={30} required value={credits} onChange={(e) => setCredits(e.target.value)} /></label>
        ) : (
          <SearchPicker key={added} kind="course" label={t('col.course')} value={course?.id ?? null} selectedLabel={course?.label}
                        onChange={(o) => { add.reset(); setCourse(o) }} />
        )}
        <button type="submit" disabled={add.isPending || (!listId && !course)}>{t('common.add')}</button>
      </div>
      {add.isError && <p className="error" role="alert">{add.error.message}</p>}
    </form>
  )
}

function AddList({ id }: { id: number }) {
  const [name, setName] = useState('')
  const add = useWrite((n: string) => ({ method: 'POST', path: admin(`/study-plans/${id}/lists`), body: { name: n } }))
  return (
    <form className="filters" onSubmit={(e) => { e.preventDefault(); add.mutate(name.trim(), { onSuccess: () => setName('') }) }}>
      <label>{t('plans.newList')}
        <input value={name} maxLength={100} placeholder={t('plans.listPlaceholder')} onChange={(e) => setName(e.target.value)} />
      </label>
      <button type="submit" disabled={add.isPending || !name.trim()}>{t('common.add')}</button>
      {add.isError && <p className="error" role="alert">{add.error.message}</p>}
    </form>
  )
}

function ListCard({ list, onRemove, busy }: { list: CourseList; onRemove: (path: string) => void; busy: boolean }) {
  const [added, setAdded] = useState(0)
  const add = useWrite((courseId: number) => ({ method: 'POST', path: admin(`/elective-lists/${list.id}/courses`), body: { courseId } }))
  return (
    <article className="card" aria-label={list.name}>
      <div className="row-between">
        <h3 className="sub">{list.name}</h3>
        <ConfirmButton label={t('common.delete')} about={list.name} danger question={t('common.deletePlain', { name: list.name })}
                       confirmLabel={t('common.delete')} busy={busy} onConfirm={() => onRemove(`/elective-lists/${list.id}`)} />
      </div>
      {list.courses.length === 0 && <p className="muted small">{t('plans.listEmpty')}</p>}
      <ul className="list plain">
        {list.courses.map((c) => (
          <li key={c.courseId} className="row-between">
            <span><strong>{c.courseCode}</strong> {c.courseName}</span>
            <button type="button" className="link" disabled={busy} aria-label={named(t('plans.remove'), `${list.name}, ${c.courseCode}`)}
                    onClick={() => onRemove(`/elective-lists/${list.id}/courses/${c.courseId}`)}>{t('plans.remove')}</button>
          </li>
        ))}
      </ul>
      <SearchPicker key={added} kind="course" label={t('plans.addCourse', { list: list.name })} value={null}
                    onChange={(o) => { if (o) add.mutate(o.id, { onSettled: () => setAdded((n) => n + 1) }) }} />
      {add.isError && <p className="error" role="alert">{add.error.message}</p>}
    </article>
  )
}
