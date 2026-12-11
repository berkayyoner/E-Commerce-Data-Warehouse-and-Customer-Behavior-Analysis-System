import { useState } from 'react'

import useT from '../../hooks/useT'
import { formatCurrency, formatNumber } from '../../utils/format'
import WidgetCard from '../dashboard/WidgetCard'
import {
  COLUMN_SCORES,
  GRID_FACES,
  buildHeatGrid,
  checkConsistency,
  dimensionKey,
  heatLevel,
  marginalTotals,
} from './rfmGrid'

/**
 * The RFM heat maps. The data has three scores, so there are three maps (recency by frequency, recency by
 * monetary, frequency by monetary) and a control to switch between them. Each cell prints its customer count and is
 * shaded by it, so the shade is never the only clue. Every map is a real table with row and column headers, and the
 * totals around it let the reader check that the three maps describe the same customers.
 */
export default function RfmHeatGrid({ resource }) {
  const { t, language } = useT()
  const [face, setFace] = useState(GRID_FACES[0].key)
  const maps = resource.data || []
  const active = GRID_FACES.findIndex((entry) => entry.key === face)
  const map = maps[active]
  const hasCustomers = maps.length > 0 && maps[0].totalCustomers > 0

  return (
    <WidgetCard
      title={t('segments.grid.title')}
      loading={resource.loading}
      error={resource.error}
      onRetry={resource.reload}
      wide
    >
      <p className="field-hint">{t('segments.grid.subtitle')}</p>
      {!hasCustomers || !map ? (
        <p className="empty-note">{t('segments.grid.empty')}</p>
      ) : (
        <>
          <div className="segmented" role="group" aria-label={t('segments.grid.faces')}>
            {GRID_FACES.map((entry) => (
              <button
                key={entry.key}
                type="button"
                className="segmented-option"
                aria-pressed={entry.key === face}
                onClick={() => setFace(entry.key)}
              >
                {t('segments.grid.face', {
                  rows: t(`segments.grid.letter.${dimensionKey(entry.rows)}`),
                  columns: t(`segments.grid.letter.${dimensionKey(entry.columns)}`),
                })}
              </button>
            ))}
          </div>
          <HeatMap map={map} language={language} t={t} />
          <Consistency maps={maps} language={language} t={t} />
        </>
      )}
    </WidgetCard>
  )
}

function HeatMap({ map, language, t }) {
  const rowName = t(`segments.grid.${dimensionKey(map.rows)}`)
  const columnName = t(`segments.grid.${dimensionKey(map.columns)}`)
  const grid = buildHeatGrid(map.cells)
  const totals = marginalTotals(grid)
  const largest = map.cells.reduce((max, cell) => Math.max(max, cell.customers), 0)

  return (
    <div className="data-table-scroll">
      <table className="heat-grid">
        <caption className="sr-only">{t('segments.grid.caption', { rows: rowName, columns: columnName })}</caption>
        <thead>
          <tr>
            <th scope="col">
              <span className="sr-only">{rowName}</span>
            </th>
            {COLUMN_SCORES.map((score) => (
              <th key={score} scope="col">
                <span className="sr-only">{columnName} </span>
                {score}
              </th>
            ))}
            <th scope="col" className="heat-total">
              {t('segments.grid.total')}
            </th>
          </tr>
        </thead>
        <tbody>
          {grid.map((row, rowIndex) => (
            <tr key={row[0].row}>
              <th scope="row">
                <span className="sr-only">{rowName} </span>
                {row[0].row}
              </th>
              {row.map((cell) => (
                <td
                  key={cell.column}
                  className={`heat-cell heat-${heatLevel(cell.customers, largest)}`}
                  title={t('segments.grid.cell', {
                    rows: rowName,
                    row: cell.row,
                    columns: columnName,
                    column: cell.column,
                    count: formatNumber(cell.customers, language),
                  })}
                >
                  {formatNumber(cell.customers, language)}
                </td>
              ))}
              <td className="heat-total">{formatNumber(totals.rows[rowIndex], language)}</td>
            </tr>
          ))}
        </tbody>
        <tfoot>
          <tr>
            <th scope="row">{t('segments.grid.total')}</th>
            {totals.columns.map((total, index) => (
              <td key={COLUMN_SCORES[index]} className="heat-total">
                {formatNumber(total, language)}
              </td>
            ))}
            <td className="heat-total">{formatNumber(map.totalCustomers, language)}</td>
          </tr>
        </tfoot>
      </table>
    </div>
  )
}

function Consistency({ maps, language, t }) {
  const check = checkConsistency(maps)
  return (
    <p className={`grid-check${check.consistent ? '' : ' is-warning'}`}>
      {t(check.consistent ? 'segments.grid.consistent' : 'segments.grid.inconsistent', {
        customers: formatNumber(check.customers, language),
        revenue: formatCurrency(check.revenue, language),
      })}
    </p>
  )
}
