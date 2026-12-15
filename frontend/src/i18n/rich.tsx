import { Fragment, type ReactNode } from 'react'
import { t, type Key } from '.'

/**
 * A text with parts that are elements, e.g. t('x') = "Open {link} to start" with link = <Link…/>.
 * Plain values are filled in as text; elements keep their place in the sentence of each language.
 */
export function Rich({ k, values }: { k: Key; values: Record<string, ReactNode> }) {
  const parts = t(k).split(/(\{\w+\})/g)
  return (
    <>
      {parts.map((part, i) => {
        const name = /^\{(\w+)\}$/.exec(part)?.[1]
        return <Fragment key={i}>{name !== undefined && name in values ? values[name] : part}</Fragment>
      })}
    </>
  )
}
