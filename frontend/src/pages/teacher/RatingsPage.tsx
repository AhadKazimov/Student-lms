import { useRatings } from '../../api/teacherApi'
import { QueryState } from '../../components/QueryState'
import { date, num } from '../../lib/format'

const stars = (n: number) => '★'.repeat(n) + '☆'.repeat(Math.max(0, 5 - n))

export function RatingsPage() {
  const query = useRatings()
  return (
    <section>
      <h1>My ratings</h1>
      <p className="muted">What students said about your teaching. Ratings are anonymous.</p>
      <QueryState query={query} empty={(d) => d.count === 0} emptyText="No ratings yet.">
        {(r) => (
          <>
            <div className="stats">
              <div className="card stat"><span className="muted">Average</span><span className="big">{num(r.average)} / 5</span></div>
              <div className="card stat"><span className="muted">Ratings</span><span className="big">{r.count}</span></div>
            </div>
            <div className="stack">
              {r.ratings.map((x, i) => (
                <article key={i} className="card">
                  <div className="row-between">
                    <span className="rating-stars" aria-label={`${x.rating} of 5`}>{stars(x.rating)}</span>
                    <span className="muted small">{x.courseCode} section {x.sectionCode}{x.createdAt && <> · {date(x.createdAt)}</>}</span>
                  </div>
                  {x.comment ? <p>{x.comment}</p> : <p className="muted small">No comment</p>}
                </article>
              ))}
            </div>
          </>
        )}
      </QueryState>
    </section>
  )
}
