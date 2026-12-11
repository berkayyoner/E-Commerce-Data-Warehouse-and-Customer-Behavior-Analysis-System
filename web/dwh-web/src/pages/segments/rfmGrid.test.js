import { translate } from '../../hooks/useT'
import { buildHeatGrid, checkConsistency, heatLevel, marginalTotals } from './rfmGrid'
import { runMessage } from './runStatus'

const t = (key, params) => translate('en', key, params)

function map(rows, columns, cells) {
  const totalCustomers = cells.reduce((sum, cell) => sum + cell.customers, 0)
  const totalRevenue = cells.reduce((sum, cell) => sum + (cell.totalRevenue || 0), 0)
  return { rows, columns, totalCustomers, totalRevenue, cells }
}

test('the grid always has five rows from score 5 to 1 and five cells from score 1 to 5', () => {
  const grid = buildHeatGrid([{ rowScore: 2, columnScore: 4, customers: 9 }])

  expect(grid.map((row) => row[0].row)).toEqual([5, 4, 3, 2, 1])
  expect(grid.every((row) => row.length === 5)).toBe(true)
  expect(grid[3].map((cell) => cell.column)).toEqual([1, 2, 3, 4, 5])
  expect(grid[3][3]).toEqual({ row: 2, column: 4, customers: 9 })
})

test('combinations without customers count zero in the grid', () => {
  const grid = buildHeatGrid([])

  expect(grid.flat().map((cell) => cell.customers)).toEqual(Array(25).fill(0))
})

test('the totals around a map add up the rows and the columns', () => {
  const grid = buildHeatGrid([
    { rowScore: 5, columnScore: 1, customers: 3 },
    { rowScore: 5, columnScore: 5, customers: 4 },
    { rowScore: 1, columnScore: 5, customers: 2 },
  ])

  expect(marginalTotals(grid)).toEqual({ rows: [7, 0, 0, 0, 2], columns: [3, 0, 0, 0, 6] })
})

test('three maps of the same customers are consistent', () => {
  // Two customers: one scores R5 F5 M5, the other R1 F1 M1.
  const maps = [
    map('RECENCY', 'FREQUENCY', [
      { rowScore: 5, columnScore: 5, customers: 1, totalRevenue: 100 },
      { rowScore: 1, columnScore: 1, customers: 1, totalRevenue: 10 },
    ]),
    map('RECENCY', 'MONETARY', [
      { rowScore: 5, columnScore: 5, customers: 1, totalRevenue: 100 },
      { rowScore: 1, columnScore: 1, customers: 1, totalRevenue: 10 },
    ]),
    map('FREQUENCY', 'MONETARY', [
      { rowScore: 5, columnScore: 5, customers: 1, totalRevenue: 100 },
      { rowScore: 1, columnScore: 1, customers: 1, totalRevenue: 10 },
    ]),
  ]

  expect(checkConsistency(maps)).toEqual({ consistent: true, customers: 2, revenue: 110 })
})

test('maps with a different customer total or a different total per score are inconsistent', () => {
  const base = map('RECENCY', 'FREQUENCY', [{ rowScore: 5, columnScore: 5, customers: 2, totalRevenue: 20 }])
  const fewer = map('RECENCY', 'MONETARY', [{ rowScore: 5, columnScore: 5, customers: 1, totalRevenue: 20 }])
  const shifted = map('RECENCY', 'MONETARY', [{ rowScore: 4, columnScore: 5, customers: 2, totalRevenue: 20 }])

  expect(checkConsistency([base, fewer]).consistent).toBe(false)
  expect(checkConsistency([base, shifted]).consistent).toBe(false)
})

test('the shade of a cell grows with its share of the fullest cell and is never empty for a customer', () => {
  expect(heatLevel(0, 40)).toBe(0)
  expect(heatLevel(0, 0)).toBe(0)
  expect(heatLevel(1, 40)).toBe(1)
  expect(heatLevel(12, 40)).toBe(2)
  expect(heatLevel(30, 40)).toBe(3)
  expect(heatLevel(40, 40)).toBe(4)
})

test('the run message says whether the run is running, finished or failed', () => {
  expect(runMessage(null, t, 'en')).toBeNull()
  expect(runMessage({ id: 4, status: 'RUNNING' }, t, 'en')).toBe('Segmentation run 4 is running. The results refresh when it finishes.')
  expect(runMessage({ id: 4, status: 'SUCCESS', customersScored: 1234 }, t, 'en')).toBe(
    'Segmentation run 4 finished. 1,234 customers were scored.',
  )
  expect(runMessage({ id: 5, status: 'FAILED', errorMessage: 'warehouse unreachable' }, t, 'en')).toBe(
    'Segmentation run 5 failed: warehouse unreachable',
  )
  expect(runMessage({ id: 6, status: 'FAILED', errorMessage: null }, t, 'en')).toBe('Segmentation run 6 failed: -')
})
