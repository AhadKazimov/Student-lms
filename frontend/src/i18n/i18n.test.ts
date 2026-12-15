import { afterEach, describe, expect, it } from 'vitest'
import az from './az.json'
import en from './en.json'
import ru from './ru.json'
import { language, setLanguage, t, tn } from '.'

const FILES: Record<string, Record<string, string>> = { en, az, ru }
const PLURAL = /_(zero|one|two|few|many|other)$/

/** The keys without their plural endings: counted texts have different forms in each language. */
const baseKeys = (dict: Record<string, string>) => new Set(Object.keys(dict).map((k) => k.replace(PLURAL, '')))
const placeholders = (text: string) => [...text.matchAll(/\{(\w+)\}/g)].map((m) => m[1]).sort()

describe('the translation files', () => {
  it('have the same texts in every language', () => {
    const reference = [...baseKeys(en)].sort()
    for (const [lang, dict] of Object.entries(FILES)) {
      expect([...baseKeys(dict)].sort(), lang).toEqual(reference)
    }
  })

  it('use the same placeholders as English', () => {
    for (const [lang, dict] of Object.entries(FILES)) {
      for (const [key, text] of Object.entries(dict)) {
        const english = en[key as keyof typeof en] ?? en[key.replace(PLURAL, '_other') as keyof typeof en]
        expect(english, `${lang} ${key} has no English text`).toBeDefined()
        expect(placeholders(text), `${lang} ${key}`).toEqual(placeholders(english))
      }
    }
  })

  it('have every plural form each language needs', () => {
    const needs: Record<string, string[]> = { en: ['one', 'other'], az: ['one', 'other'], ru: ['one', 'few', 'many', 'other'] }
    const counted = new Set(Object.keys(en).filter((k) => PLURAL.test(k)).map((k) => k.replace(PLURAL, '')))
    for (const [lang, forms] of Object.entries(needs)) {
      for (const key of counted) {
        for (const form of forms) expect(FILES[lang][`${key}_${form}`], `${lang} ${key}_${form}`).toBeDefined()
      }
    }
  })

  it('have no empty texts', () => {
    for (const [lang, dict] of Object.entries(FILES)) {
      for (const [key, text] of Object.entries(dict)) expect(text.trim(), `${lang} ${key}`).not.toBe('')
    }
  })
})

describe('t and tn', () => {
  afterEach(() => setLanguage('en'))

  it('fill in placeholders in the chosen language', () => {
    expect(t('dash.welcome', { name: 'Aysel' })).toBe('Welcome, Aysel')
    setLanguage('az')
    expect(language()).toBe('az')
    expect(t('dash.welcome', { name: 'Aysel' })).toBe('Xoş gəldiniz, Aysel')
    setLanguage('ru')
    expect(t('dash.welcome', { name: 'Aysel' })).toBe('Добро пожаловать, Aysel')
  })

  it('pick the plural form by the language rules', () => {
    expect(tn('common.students', 1)).toBe('1 student')
    expect(tn('common.students', 3)).toBe('3 students')
    setLanguage('ru')
    expect(tn('common.students', 1)).toBe('1 студент')
    expect(tn('common.students', 3)).toBe('3 студента')
    expect(tn('common.students', 5)).toBe('5 студентов')
    expect(tn('common.students', 21)).toBe('21 студент')
  })

  it('remember the choice in this browser', () => {
    setLanguage('ru')
    expect(localStorage.getItem('lms.lang')).toBe('ru')
    expect(document.documentElement.lang).toBe('ru')
  })
})
