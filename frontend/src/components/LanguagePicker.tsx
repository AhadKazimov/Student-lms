import { LANGUAGES, setLanguage, t, useLanguage } from '../i18n'

/** English, Azerbaijani or Russian; the pick is kept in this browser and every screen redraws in it. */
export function LanguagePicker() {
  const lang = useLanguage()
  return (
    <div className="lang-picker" role="group" aria-label={t('lang.choose')}>
      {LANGUAGES.map((l) => (
        <button key={l.code} type="button" lang={l.code} title={l.name} aria-label={l.name} aria-pressed={lang === l.code}
                className={lang === l.code ? 'on' : undefined} onClick={() => setLanguage(l.code)}>
          {l.short}
        </button>
      ))}
    </div>
  )
}
