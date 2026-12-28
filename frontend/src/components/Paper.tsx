import { Printer } from 'lucide-react'
import { t } from '../i18n'

// What the pages made for paper share (see .paper in index.css): the menu and .no-print stay off the paper.

/** Opens the browser's print window, which can also save a PDF. */
export function PrintButton() {
  return (
    <p className="no-print row">
      <button type="button" onClick={() => window.print()}><Printer size={16} aria-hidden="true" /> {t('tprint.print')}</button>
      <span className="muted small">{t('tprint.hint')}</span>
    </p>
  )
}

/** Lines to sign and stamp on. */
export function Signatures() {
  return (
    <div className="signatures">
      <span>{t('tprint.registrar')}</span><span>{t('tprint.signature')}</span><span>{t('tprint.stamp')}</span>
    </div>
  )
}
