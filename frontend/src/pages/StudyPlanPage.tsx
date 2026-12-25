import { Link } from 'react-router'
import { useStudyPlan } from '../api/queries'
import { QueryState } from '../components/QueryState'
import { StudyPlanView } from '../components/StudyPlanView'
import { t } from '../i18n'

export function StudyPlanPage() {
  return (
    <section>
      <div className="row-between">
        <h1>{t('menu.studyPlan')}</h1>
        <Link to="/enroll">{t('courses.findSection')}</Link>
      </div>
      <QueryState query={useStudyPlan()}>{(plan) => <StudyPlanView plan={plan} />}</QueryState>
    </section>
  )
}
