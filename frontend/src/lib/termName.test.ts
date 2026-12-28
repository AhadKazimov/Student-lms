import { afterEach, expect, it } from 'vitest'
import { setLanguage } from '../i18n'
import { studyYear, termName } from './termName'

afterEach(() => setLanguage('en'))

it('names the year of study in each language, with the right Azerbaijani endings', () => {
  expect(studyYear(3)).toBe('year 3')
  setLanguage('ru')
  expect(studyYear(3)).toBe('3 курс')
  setLanguage('az')
  expect([1, 2, 3, 4, 5, 6, 7, 8].map(studyYear)).toEqual(
    ['1-ci kurs', '2-ci kurs', '3-cü kurs', '4-cü kurs', '5-ci kurs', '6-cı kurs', '7-ci kurs', '8-ci kurs'])
  expect(termName({ year: 4, season: 'FALL' })).toMatch(/^4-cü kurs · /)
})
