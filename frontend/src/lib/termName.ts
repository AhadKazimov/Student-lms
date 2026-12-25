import type { PlanTerm } from '../api/types'
import { t, type Key } from '../i18n'

/** "Year 1 · Fall" */
export const termName = (x: Pick<PlanTerm, 'year' | 'season'>) => t('plan.term', { year: x.year, season: t(`plan.${x.season}` as Key) })
