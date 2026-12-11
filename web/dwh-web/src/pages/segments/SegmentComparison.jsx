import useT from '../../hooks/useT'
import { formatDecimal, formatNumber, formatPercent } from '../../utils/format'
import WidgetCard from '../dashboard/WidgetCard'
import { heatLevel } from './rfmGrid'

/**
 * The rule based RFM segments against the K-Means clusters. The table counts customers that are in both a segment
 * and a cluster; the cell with the most customers of every cluster is marked. The measures below say how much the
 * two methods agree.
 */
export default function SegmentComparison({ resource }) {
  const { t, language } = useT()
  const comparison = resource.data
  const hasData = comparison && comparison.customers > 0
  const largest = hasData ? Math.max(...comparison.counts.flat()) : 0

  return (
    <WidgetCard
      title={t('segments.comparison.title')}
      loading={resource.loading}
      error={resource.error}
      onRetry={resource.reload}
      wide
    >
      <p className="field-hint">{t('segments.comparison.subtitle')}</p>
      {!hasData ? (
        <p className="empty-note">{t('segments.comparison.empty')}</p>
      ) : (
        <>
          <div className="data-table-scroll">
            <table className="heat-grid comparison-table">
              <caption className="sr-only">{t('segments.comparison.caption')}</caption>
              <thead>
                <tr>
                  <th scope="col">
                    <span className="sr-only">{t('segments.comparison.segment')}</span>
                  </th>
                  {comparison.clusters.map((cluster) => (
                    <th key={cluster.clusterId} scope="col">
                      {cluster.label}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {comparison.segments.map((segment, row) => (
                  <tr key={segment}>
                    <th scope="row">{segment}</th>
                    {comparison.clusters.map((cluster, column) => {
                      const count = comparison.counts[row][column]
                      const dominant = comparison.dominantSegment[column] === segment
                      return (
                        <td
                          key={cluster.clusterId}
                          className={`heat-cell heat-${heatLevel(count, largest)}${dominant ? ' is-dominant' : ''}`}
                          title={dominant ? t('segments.comparison.dominant') : undefined}
                        >
                          {formatNumber(count, language)}
                        </td>
                      )
                    })}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <p className="field-hint">{t('segments.comparison.legend')}</p>

          <dl className="measure-list">
            <Measure
              label={t('segments.comparison.agreement')}
              hint={t('segments.comparison.agreementHint')}
              value={formatPercent(comparison.agreement, language)}
            />
            <Measure
              label={t('segments.comparison.disagreeing')}
              hint={t('segments.comparison.disagreeingHint')}
              value={`${formatNumber(comparison.disagreeing, language)} / ${formatNumber(comparison.customers, language)}`}
            />
            <Measure
              label={t('segments.comparison.reverse')}
              hint={t('segments.comparison.reverseHint')}
              value={formatPercent(comparison.reverseAgreement, language)}
            />
            <Measure
              label={t('segments.comparison.rand')}
              hint={t('segments.comparison.randHint')}
              value={formatDecimal(comparison.adjustedRand, language, 3)}
            />
            <Measure
              label={t('segments.comparison.nmi')}
              hint={t('segments.comparison.nmiHint')}
              value={formatDecimal(comparison.normalizedMutualInfo, language, 3)}
            />
            <Measure
              label={t('segments.comparison.silhouette')}
              hint={t('segments.comparison.silhouetteHint')}
              value={comparison.silhouette === null ? '-' : formatDecimal(comparison.silhouette, language, 3)}
            />
          </dl>
        </>
      )}
    </WidgetCard>
  )
}

function Measure({ label, hint, value }) {
  return (
    <div className="measure">
      <dt>{label}</dt>
      <dd>{value}</dd>
      <dd className="field-hint">{hint}</dd>
    </div>
  )
}
