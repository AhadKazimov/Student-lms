import { useDeferredValue, useState } from 'react'
import { useLocation, useNavigationType, useSearchParams } from 'react-router'
import { withoutPage } from './usePage'

/**
 * A search box whose text lives in the address (?q=…), so Back and shared links keep it. Typing goes back to the
 * first page and leaves no history entry per letter. `q` is the text to search for; `search` is what the box shows.
 */
export function useSearch() {
  const [params, setParams] = useSearchParams()
  const { key } = useLocation()
  const type = useNavigationType()
  const inAddress = params.get('q') ?? ''
  const [search, setText] = useState(inAddress)
  // Someone went to another address of the same page (Back, or its menu link): show that address's search.
  const [seen, setSeen] = useState(key)
  if (key !== seen) {
    setSeen(key)
    if (type !== 'REPLACE') setText(inAddress)
  }
  const setSearch = (text: string) => {
    setText(text)
    const next = withoutPage(params)
    if (text.trim()) next.set('q', text.trim()); else next.delete('q')
    setParams(next, { replace: true })
  }
  return { search, setSearch, q: useDeferredValue(search.trim()) }
}

/** Sets one filter in the address (empty removes it) and goes back to the first page. */
export function useSetFilter() {
  const [params, setParams] = useSearchParams()
  return (name: string, value: string) => {
    const next = withoutPage(params)
    if (value) next.set(name, value); else next.delete(name)
    setParams(next, { replace: true })
  }
}
