import { useAssistant } from '../api/assistantApi'
import { QueryState } from '../components/QueryState'
import { t } from '../i18n'
import { dateTime } from '../lib/format'

/** The university's own rules, as the office wrote them. */
export function RulesPage() {
  const info = useAssistant()
  return (
    <section>
      <h1>{t('menu.rules')}</h1>
      <QueryState query={info} empty={(d) => !d.rules} emptyText={t('assist.noRules')}>
        {(d) => (
          <div className="card">
            <p className="pre-line">{d.rules}</p>
            {d.rulesUpdatedAt && <p className="muted small">{t('assist.updated', { date: dateTime(d.rulesUpdatedAt) })}</p>}
          </div>
        )}
      </QueryState>
    </section>
  )
}
