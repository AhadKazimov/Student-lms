import type { PlanCourse, PlanItem, PlanProgress, StudyPlan } from '../api/types'
import { t, tn, type Key } from '../i18n'
import { studyYear, termName } from '../lib/termName'

const STATUS: Record<PlanProgress, { text: Key; look: string }> = {
  PASSED: { text: 'plan.passed', look: 'status-active' },
  TAKING: { text: 'plan.taking', look: 'status-submitted' },
  FAILED: { text: 'plan.failed', look: 'status-absent' },
  TODO: { text: 'plan.todo', look: '' },
}

/** One student's way through their program: every term with its courses and where they stand, then the choices. */
export function StudyPlanView({ plan }: { plan: StudyPlan }) {
  if (plan.terms.length === 0) return <p className="muted">{t('plan.none', { program: plan.programName })}</p>
  const share = (n: number) => `${Math.min(100, (n / Math.max(1, plan.totalCredits)) * 100)}%`
  return (
    <>
      <div className="card">
        <p><strong>{plan.programName}</strong>{plan.yearOfStudy != null && ` · ${studyYear(plan.yearOfStudy)}`}</p>
        <p>{t('plan.credits', { done: plan.earnedCredits, total: plan.totalCredits })}
          {plan.takingCredits > 0 && <span className="muted"> · {t('plan.takingCredits', { n: plan.takingCredits })}</span>}</p>
        <div className="plan-bar" aria-hidden="true">
          <span className="done" style={{ width: share(plan.earnedCredits) }} />
          <span className="now" style={{ width: share(plan.takingCredits) }} />
        </div>
      </div>
      <div className="plan-terms">
        {plan.terms.map((term) => (
          <article key={`${term.year}${term.season}`} className={term.current ? 'card current' : 'card'} aria-label={termName(term)}>
            <div className="row-between">
              <h2 className="sub">{termName(term)}</h2>
              <span className="muted small">{term.current && <strong>{t('plan.now')} · </strong>}{tn('common.credits', term.credits)}</span>
            </div>
            <ul className="list plain">
              {term.items.map((i) => <li key={i.id} className="row-between"><Line item={i} /><Status status={i.status} course={i.course} /></li>)}
            </ul>
          </article>
        ))}
      </div>
      {plan.lists.length > 0 && <h2>{t('plan.electives')}</h2>}
      {plan.lists.length > 0 && <p className="muted small">{t('plan.electivesNote')}</p>}
      <div className="stack">{plan.lists.map((l) => (
        <details key={l.id} className="card">
          <summary>{l.name} <span className="muted small">({l.courses.length})</span></summary>
          <ul className="list plain">
            {l.courses.map((c) => <li key={c.courseId} className="row-between"><CourseText course={c} /><Status status={c.status} course={c} /></li>)}
          </ul>
        </details>
      ))}</div>
      {plan.others.length > 0 && (
        <>
          <h2>{t('plan.others')}</h2>
          <p className="muted small">{t('plan.othersNote')}</p>
          <ul className="card list plain">
            {plan.others.map((c) => <li key={c.courseId} className="row-between"><CourseText course={c} /><Status status={c.status} course={c} /></li>)}
          </ul>
        </>
      )}
    </>
  )
}

function CourseText({ course: c }: { course: PlanCourse }) {
  return <span><strong>{c.courseCode}</strong> {c.courseName}{c.credits != null && <span className="muted small"> · {tn('common.credits', c.credits)}</span>}
    {c.semester && <span className="muted small"> · {c.semester}</span>}
    {(c.status === 'TODO' || c.status === 'FAILED') && !!c.prerequisites?.length && <span className="muted small"> · {t('prereq.requires', { list: c.prerequisites.join(', ') })}</span>}</span>
}

function Line({ item: i }: { item: PlanItem }) {
  if (!i.course) return <span>{t('plan.choose', { list: i.listName ?? '' })}<span className="muted small"> · {tn('common.credits', i.credits)}</span></span>
  return <span><CourseText course={i.course} />{i.listName && <span className="muted small"> · {i.listName}</span>}</span>
}

function Status({ status, course }: { status: PlanProgress | null; course: PlanCourse | null }) {
  if (!status) return null
  const { text, look } = STATUS[status]
  return (
    <span className={`status ${look}`.trim()}>{t(text)}{course?.letterGrade && ` · ${course.letterGrade}`}</span>
  )
}
