import { useId, type ReactNode } from 'react'
import { moveByArrow } from '../lib/arrowKeys'
import { showActiveTab } from '../lib/showActiveTab'
import { t, type Key } from '../i18n'

/** A row of tabs and the chosen one's content. Tab goes to the chosen tab and on to its content; the arrow keys switch. */
export function Tabs<T extends string>({ tabs, active, onChange, children }: {
  tabs: readonly { id: T; label: Key }[]
  active: T
  onChange: (id: T) => void
  children: ReactNode
}) {
  const id = useId()
  return (
    <>
      <div role="tablist" className="tabs"
           onKeyDown={(e) => {
             const next = moveByArrow(e)
             if (next !== null) onChange(tabs[next].id)
           }}>
        {tabs.map((x) => (
          <button key={x.id} id={`${id}-${x.id}`} ref={active === x.id ? showActiveTab : undefined} type="button" role="tab"
                  aria-selected={active === x.id} aria-controls={active === x.id ? `${id}-panel` : undefined}
                  tabIndex={active === x.id ? 0 : -1} className={active === x.id ? 'tab active' : 'tab'}
                  onClick={() => onChange(x.id)}>
            {t(x.label)}
          </button>
        ))}
      </div>
      <div role="tabpanel" id={`${id}-panel`} aria-labelledby={`${id}-${active}`}>{children}</div>
    </>
  )
}
