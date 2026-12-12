import { useSearchParams } from 'react-router'

/**
 * The page number in the address (?page=2 is the second page), so Back and shared links keep it.
 * Returns it counted from 0, and a setter that also counts from 0.
 */
export function usePage(): [number, (page: number) => void] {
  const [params, setParams] = useSearchParams()
  const n = Number(params.get('page'))
  const page = Number.isInteger(n) && n > 1 ? n - 1 : 0
  const setPage = (p: number) => {
    const next = new URLSearchParams(params)
    if (p > 0) next.set('page', String(p + 1)); else next.delete('page')
    setParams(next)
  }
  return [page, setPage]
}

/** For filters that live in the address: changing one goes back to the first page. */
export function withoutPage(params: URLSearchParams): URLSearchParams {
  const next = new URLSearchParams(params)
  next.delete('page')
  return next
}
