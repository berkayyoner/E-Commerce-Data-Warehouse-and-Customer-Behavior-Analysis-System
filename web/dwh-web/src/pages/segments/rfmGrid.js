export const ROW_SCORES = Object.freeze([5, 4, 3, 2, 1])
export const COLUMN_SCORES = Object.freeze([1, 2, 3, 4, 5])

/** The three faces of the RFM cube: each map shows two of the three scores. */
export const GRID_FACES = Object.freeze([
  { key: 'RF', rows: 'RECENCY', columns: 'FREQUENCY' },
  { key: 'RM', rows: 'RECENCY', columns: 'MONETARY' },
  { key: 'FM', rows: 'FREQUENCY', columns: 'MONETARY' },
])

const DIMENSION_KEYS = Object.freeze({
  RECENCY: 'recency',
  FREQUENCY: 'frequency',
  MONETARY: 'monetary',
})

/** The translation key suffix of a score: recency, frequency or monetary. */
export function dimensionKey(dimension) {
  return DIMENSION_KEYS[dimension]
}

/**
 * The full 5 by 5 grid of one map: rows run from score 5 down to 1, columns from 1 to 5. The service returns only
 * the combinations that have customers, so the others count zero here.
 */
export function buildHeatGrid(cells) {
  const counts = new Map(cells.map((cell) => [`${cell.rowScore}-${cell.columnScore}`, cell.customers]))
  return ROW_SCORES.map((row) =>
    COLUMN_SCORES.map((column) => ({
      row,
      column,
      customers: counts.get(`${row}-${column}`) || 0,
    })),
  )
}

/** Customers per row score and per column score, in the order of ROW_SCORES and COLUMN_SCORES. */
export function marginalTotals(grid) {
  return {
    rows: grid.map((row) => row.reduce((sum, cell) => sum + cell.customers, 0)),
    columns: COLUMN_SCORES.map((_, index) => grid.reduce((sum, row) => sum + row[index].customers, 0)),
  }
}

/** The customers of one score, from the row totals of a map that has the score on its rows. */
function totalsOfScore(map, dimension) {
  const grid = buildHeatGrid(map.cells)
  const totals = marginalTotals(grid)
  if (map.rows === dimension) {
    return Object.fromEntries(ROW_SCORES.map((score, index) => [score, totals.rows[index]]))
  }
  return Object.fromEntries(COLUMN_SCORES.map((score, index) => [score, totals.columns[index]]))
}

/**
 * Checks that the maps tell the same story: every map holds the same customers and the same revenue, and a score
 * that appears in two maps has the same number of customers per value in both.
 */
export function checkConsistency(maps) {
  if (maps.length === 0) {
    return { consistent: true, customers: 0, revenue: 0 }
  }
  const customers = maps[0].totalCustomers
  const revenue = maps[0].totalRevenue
  const sameTotals = maps.every(
    (map) => map.totalCustomers === customers && Math.abs(map.totalRevenue - revenue) < 0.5,
  )
  const seen = new Map()
  let sameMarginals = true
  maps.forEach((map) => {
    ;[map.rows, map.columns].forEach((dimension) => {
      const totals = totalsOfScore(map, dimension)
      const earlier = seen.get(dimension)
      if (!earlier) {
        seen.set(dimension, totals)
      } else if (JSON.stringify(earlier) !== JSON.stringify(totals)) {
        sameMarginals = false
      }
    })
  })
  return { consistent: sameTotals && sameMarginals, customers, revenue }
}

/** Shade of a cell from 0 (no customers) to 4 (the fullest cell of the grid). */
export function heatLevel(customers, largest) {
  if (customers <= 0 || largest <= 0) {
    return 0
  }
  return Math.min(4, Math.ceil((customers / largest) * 4))
}
