import useT from '../../hooks/useT'
import { formatCurrency, formatDateTime, formatNumber } from '../../utils/format'
import WidgetCard from '../dashboard/WidgetCard'

/** The sign and the size of a change, for example "+130" or "-50". */
function delta(current, previous, language) {
  const difference = current - previous
  if (difference === 0) {
    return '0'
  }
  return `${difference > 0 ? '+' : '-'}${formatNumber(Math.abs(difference), language)}`
}

/**
 * The two newest segmentation runs side by side. After a new batch of orders was loaded and the warehouse and the
 * segments were refreshed, this shows which segments and clusters grew or shrank.
 */
export default function RunChanges({ resource }) {
  const { t, language } = useT()
  const changes = resource.data
  const hasPrevious = changes && changes.previous

  return (
    <WidgetCard
      title={t('segments.changes.title')}
      loading={resource.loading}
      error={resource.error}
      onRetry={resource.reload}
      wide
    >
      {!changes || !changes.latest ? (
        <p className="empty-note">{t('segments.changes.empty')}</p>
      ) : !hasPrevious ? (
        <p className="empty-note">{t('segments.changes.single')}</p>
      ) : (
        <>
          <p className="field-hint">
            {t('segments.changes.runs', {
              previous: changes.previous.runId,
              previousDate: formatDateTime(changes.previous.finishedAt, language),
              latest: changes.latest.runId,
              latestDate: formatDateTime(changes.latest.finishedAt, language),
            })}
          </p>
          <ChangeTable
            caption={t('segments.changes.segments')}
            nameHeader={t('segments.summary.columns.segment')}
            rows={changes.segments.map((row) => ({
              name: row.segment,
              previous: row.previousCustomers,
              current: row.currentCustomers,
              previousValue: row.previousRevenue,
              currentValue: row.currentRevenue,
            }))}
            valueHeader={t('segments.summary.columns.revenue')}
            language={language}
            t={t}
          />
          <ChangeTable
            caption={t('segments.changes.clusters')}
            nameHeader={t('segments.clusters.columns.label')}
            rows={changes.clusters.map((row) => ({
              name: row.label,
              previous: row.previousCustomers,
              current: row.currentCustomers,
              previousValue: row.previousAverageMonetary,
              currentValue: row.currentAverageMonetary,
            }))}
            valueHeader={t('segments.clusters.columns.monetary')}
            language={language}
            t={t}
          />
        </>
      )}
    </WidgetCard>
  )
}

function ChangeTable({ caption, nameHeader, valueHeader, rows, language, t }) {
  return (
    <div className="data-table-scroll">
      <table className="plain-table">
        <caption>{caption}</caption>
        <thead>
          <tr>
            <th scope="col">{nameHeader}</th>
            <th scope="col">{t('segments.changes.before')}</th>
            <th scope="col">{t('segments.changes.after')}</th>
            <th scope="col">{t('segments.changes.change')}</th>
            <th scope="col">{valueHeader} ({t('segments.changes.before')})</th>
            <th scope="col">{valueHeader} ({t('segments.changes.after')})</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => (
            <tr key={row.name}>
              <th scope="row">{row.name}</th>
              <td>{formatNumber(row.previous, language)}</td>
              <td>{formatNumber(row.current, language)}</td>
              <td>{delta(row.current, row.previous, language)}</td>
              <td>{formatCurrency(row.previousValue, language)}</td>
              <td>{formatCurrency(row.currentValue, language)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
