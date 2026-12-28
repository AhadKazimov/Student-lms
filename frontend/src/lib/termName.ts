import type { PlanTerm } from '../api/types'
import { language, t, type Key } from '../i18n'

/** Azerbaijani ordinals end differently: 1-ci, 3-cü, 6-cı. There are at most 8 years. */
const AZ_ENDINGS = ['ci', 'ci', 'cü', 'cü', 'ci', 'cı', 'ci', 'ci']
const nth = (year: number) => (language() === 'az' ? `${year}-${AZ_ENDINGS[year - 1] ?? 'ci'}` : year)

/** "year 2", for a sentence or list of facts */
export const studyYear = (year: number) => t('person.year', { n: nth(year) })

/** "Year 1 · Fall" */
export const termName = (x: Pick<PlanTerm, 'year' | 'season'>) => t('plan.term', { year: nth(x.year), season: t(`plan.${x.season}` as Key) })
