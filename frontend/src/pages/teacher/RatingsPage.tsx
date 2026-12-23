import { useRatings } from '../../api/teacherApi'
import { QueryState } from '../../components/QueryState'
import { date, num } from '../../lib/format'
import { t } from '../../i18n'

const stars = (n: number) => '★'.repeat(n) + '☆'.repeat(Math.max(0, 5 - n))

export function RatingsPage() {
  const query = useRatings()
  return (
    <section>
      <h1>{t('menu.myRatings')}</h1>
      <p className="muted">{t('ratings.intro')}</p>
      <QueryState query={query} empty={(d) => d.count === 0} emptyText={t('ratings.empty')}>
        {(r) => (
          <>
            <div className="stats">
              <div className="card stat"><span className="muted">{t('ratings.average')}</span><span className="big">{num(r.average)} / 5</span></div>
              <div className="card stat"><span className="muted">{t('ratings.count')}</span><span className="big">{r.count}</span></div>
            </div>
            <div className="stack">
              {r.ratings.map((x, i) => (
                <article key={i} className="card">
                  <div className="row-between">
                    <span className="rating-stars" role="img" aria-label={t('course.ofFive', { n: x.rating })}>{stars(x.rating)}</span>
                    <span className="muted small">{x.courseCode} {t('common.sectionCode', { code: x.sectionCode })}{x.createdAt && <> · {date(x.createdAt)}</>}</span>
                  </div>
                  {x.comment ? <p>{x.comment}</p> : <p className="muted small">{t('ratings.noComment')}</p>}
                </article>
              ))}
            </div>
          </>
        )}
      </QueryState>
    </section>
  )
}
