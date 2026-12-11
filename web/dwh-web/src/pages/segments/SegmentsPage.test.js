import { act, fireEvent, screen, waitFor, within } from '@testing-library/react'

import { segmentationApi } from '../../api/resources'
import Toasts from '../../components/ui/Toasts'
import { ANALYST_USER, renderWithProviders } from '../../test-utils'
import SegmentsPage from './SegmentsPage'

jest.mock('../../api/resources', () => ({
  segmentationApi: {
    segments: jest.fn(),
    rfmGrid: jest.fn(),
    comparison: jest.fn(),
    changes: jest.fn(),
    clusters: jest.fn(),
    customers: jest.fn(),
    startRun: jest.fn(),
    getRun: jest.fn(),
  },
}))

const SEGMENTS = [
  {
    segment: 'Champions',
    customers: 300,
    share: 0.1,
    averageRecencyDays: 12.4,
    averageFrequency: 8.2,
    averageMonetary: 950,
    totalRevenue: 285000,
  },
  {
    segment: 'Lost',
    customers: 120,
    share: 0.04,
    averageRecencyDays: 300,
    averageFrequency: 1.2,
    averageMonetary: 120,
    totalRevenue: 14400,
  },
]

// Three groups of customers with their R, F and M scores; every map is built from the same groups.
const SCORED_GROUPS = [
  { scores: { RECENCY: 5, FREQUENCY: 5, MONETARY: 5 }, customers: 40, revenue: 40000 },
  { scores: { RECENCY: 3, FREQUENCY: 2, MONETARY: 3 }, customers: 12, revenue: 2400 },
  { scores: { RECENCY: 1, FREQUENCY: 1, MONETARY: 1 }, customers: 7, revenue: 350 },
]

function gridFor(rows, columns) {
  const cells = SCORED_GROUPS.map((group) => ({
    rowScore: group.scores[rows],
    columnScore: group.scores[columns],
    customers: group.customers,
    averageMonetary: group.revenue / group.customers,
    totalRevenue: group.revenue,
  }))
  return { rows, columns, totalCustomers: 59, totalRevenue: 42750, cells }
}

const COMPARISON = {
  segments: ['Champions', 'Lost'],
  clusters: [
    { clusterId: 0, label: 'Loyal big spenders' },
    { clusterId: 1, label: 'Dormant' },
  ],
  counts: [
    [150, 20],
    [10, 120],
  ],
  dominantSegment: ['Champions', 'Lost'],
  customers: 300,
  agreeing: 270,
  disagreeing: 30,
  agreement: 0.9,
  reverseAgreement: 0.88,
  adjustedRand: 0.612,
  normalizedMutualInfo: 0.55,
  silhouette: 0.41,
}

const CHANGES = {
  previous: { runId: 3, finishedAt: '2026-11-20T10:00:00Z', etlRunId: 1, customers: 900, chosenK: 3, silhouette: 0.4 },
  latest: { runId: 4, finishedAt: '2026-12-01T10:00:00Z', etlRunId: 2, customers: 950, chosenK: 3, silhouette: 0.41 },
  segments: [{ segment: 'Champions', previousCustomers: 100, currentCustomers: 130, previousRevenue: 50000, currentRevenue: 67600 }],
  clusters: [
    { label: 'Dormant', previousCustomers: 300, currentCustomers: 250, previousAverageMonetary: 90, currentAverageMonetary: 88 },
  ],
}

const CLUSTERS = {
  clusters: [
    {
      clusterId: 0,
      label: 'Loyal big spenders',
      customers: 200,
      share: 0.5,
      averageRecencyDays: 10,
      averageFrequency: 6,
      averageMonetary: 800,
    },
    {
      clusterId: 1,
      label: 'Dormant',
      customers: 200,
      share: 0.5,
      averageRecencyDays: 200,
      averageFrequency: 1,
      averageMonetary: 90,
    },
  ],
  elbow: [
    { k: 2, inertia: 900 },
    { k: 3, inertia: 500 },
    { k: 4, inertia: 420 },
  ],
  chosenK: 3,
}

const CUSTOMERS = {
  content: [
    {
      customerId: '1-3-120',
      name: 'Ayse Demir',
      region: 'Marmara',
      recencyDays: 12,
      frequency: 8,
      monetary: 950,
      rScore: 5,
      fScore: 5,
      mScore: 5,
      segment: 'Champions',
      clusterId: 0,
      clusterLabel: 'Loyal big spenders',
    },
  ],
  total: 1,
  page: 0,
  size: 20,
}

const RUN_RUNNING = { id: 9, status: 'RUNNING', startedAt: '2026-11-22T08:00:00Z', customersScored: null, chosenK: null }
const RUN_DONE = { ...RUN_RUNNING, status: 'SUCCESS', customersScored: 950, chosenK: 3 }

beforeEach(() => {
  segmentationApi.segments.mockResolvedValue(SEGMENTS)
  segmentationApi.rfmGrid.mockImplementation(({ rows, columns }) => Promise.resolve(gridFor(rows, columns)))
  segmentationApi.comparison.mockResolvedValue(COMPARISON)
  segmentationApi.changes.mockResolvedValue(CHANGES)
  segmentationApi.clusters.mockResolvedValue(CLUSTERS)
  segmentationApi.customers.mockResolvedValue(CUSTOMERS)
  segmentationApi.startRun.mockResolvedValue(RUN_RUNNING)
  segmentationApi.getRun.mockImplementation(() => Promise.resolve({ run: { ...RUN_DONE }, elbow: [], clusters: [] }))
})

afterEach(() => {
  jest.useRealTimers()
})

test('the summary table gives each segment its customers, share and revenue', async () => {
  renderWithProviders(<SegmentsPage />)

  const table = await screen.findByRole('table', { name: 'Segment summary' })
  const champions = within(table).getByText('Champions').closest('tr')
  expect(within(champions).getByText('300')).toBeInTheDocument()
  expect(within(champions).getByText('10%')).toBeInTheDocument()
  expect(within(champions).getByText('12.4')).toBeInTheDocument()
})

test('the revenue per segment is drawn as bars and can be shown as a table', async () => {
  renderWithProviders(<SegmentsPage />)
  await screen.findByRole('table', { name: 'Segment summary' })

  expect(screen.getByRole('list', { name: /Total revenue of 2 segments/ })).toBeInTheDocument()
  const revenueSection = screen.getByRole('heading', { name: 'Revenue per segment' }).closest('section')
  fireEvent.click(within(revenueSection).getByRole('button', { name: 'Show as table' }))

  const revenueTable = screen.getByRole('table', { name: /Total revenue of 2 segments/ })
  expect(within(revenueTable).getByText('Lost')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Show as chart' })).toBeInTheDocument()
})

test('the RFM heat grid has one cell per score pair, with the customer counts printed in place', async () => {
  renderWithProviders(<SegmentsPage />)

  const grid = await screen.findByRole('table', { name: 'Customers by Recency score and Frequency score' })
  const rows = within(grid).getAllByRole('row').slice(1, 6)
  const values = rows.map((row) => within(row).getAllByRole('cell').map((cell) => cell.textContent))

  expect(values).toEqual([
    ['0', '0', '0', '0', '40', '40'],
    ['0', '0', '0', '0', '0', '0'],
    ['0', '12', '0', '0', '0', '12'],
    ['0', '0', '0', '0', '0', '0'],
    ['7', '0', '0', '0', '0', '7'],
  ])
})

test('the heat grid has real headers for the scores and shades by customer count', async () => {
  renderWithProviders(<SegmentsPage />)
  const grid = await screen.findByRole('table', { name: 'Customers by Recency score and Frequency score' })

  expect(within(grid).getByRole('columnheader', { name: /Frequency score 3/ })).toBeInTheDocument()
  expect(within(grid).getByRole('rowheader', { name: /Recency score 5/ })).toBeInTheDocument()

  const fullest = within(grid).getAllByRole('cell', { name: '40' })[0]
  const middle = within(grid).getAllByRole('cell', { name: '12' })[0]
  const smallest = within(grid).getAllByRole('cell', { name: '7' })[0]
  const empty = within(grid).getAllByRole('cell', { name: '0' })[0]
  expect(fullest).toHaveClass('heat-4')
  expect(middle).toHaveClass('heat-2')
  expect(smallest).toHaveClass('heat-1')
  expect(empty).toHaveClass('heat-0')
})

test('the other faces of the heat map show the monetary score and the totals are checked', async () => {
  renderWithProviders(<SegmentsPage />)
  await screen.findByRole('table', { name: 'Customers by Recency score and Frequency score' })

  fireEvent.click(screen.getByRole('button', { name: 'R by M' }))
  expect(await screen.findByRole('table', { name: 'Customers by Recency score and Monetary score' })).toBeInTheDocument()
  fireEvent.click(screen.getByRole('button', { name: 'F by M' }))
  expect(await screen.findByRole('table', { name: 'Customers by Frequency score and Monetary score' })).toBeInTheDocument()

  expect(segmentationApi.rfmGrid).toHaveBeenCalledWith({ rows: 'RECENCY', columns: 'MONETARY' })
  expect(screen.getByText(/Check passed: all three maps hold the same 59 customers/)).toBeInTheDocument()
})

test('the clusters table lists each cluster and the elbow chart marks the chosen k', async () => {
  const { container } = renderWithProviders(<SegmentsPage />)

  const clusters = await screen.findByRole('table', { name: 'K-Means clusters' })
  expect(within(clusters).getByText('Loyal big spenders')).toBeInTheDocument()
  expect(screen.getByText('Chosen k: 3')).toBeInTheDocument()

  const chart = screen.getByRole('img', { name: 'Inertia for k from 2 to 4. The chosen k is 3.' })
  expect(chart.querySelectorAll('.elbow-point')).toHaveLength(3)
  expect(container.querySelectorAll('.elbow-point.is-chosen')).toHaveLength(1)
  expect(chart.querySelector('.elbow-point.is-chosen')).toBeInTheDocument()
})

test('the elbow values can be shown as a table with the chosen k highlighted', async () => {
  renderWithProviders(<SegmentsPage />)
  await screen.findByRole('table', { name: 'K-Means clusters' })

  const elbowSection = screen.getByRole('heading', { name: 'Elbow method' }).closest('section')
  fireEvent.click(within(elbowSection).getByRole('button', { name: 'Show as table' }))

  const elbowTable = screen.getByRole('table', { name: 'Inertia by k' })
  const chosenRow = within(elbowTable).getByText('500').closest('tr')
  expect(chosenRow).toHaveClass('is-chosen-row')
  expect(within(chosenRow).getByText('500')).toBeInTheDocument()
})

test('the customers table shows the scores, segment and cluster of each customer', async () => {
  renderWithProviders(<SegmentsPage />)

  const section = (await screen.findByRole('heading', { name: 'Customers' })).closest('section')
  const row = within(section).getByText('Ayse Demir').closest('tr')
  expect(within(row).getByText('5 / 5 / 5')).toBeInTheDocument()
  expect(within(row).getByText('Champions')).toBeInTheDocument()
  expect(within(row).getByText('Loyal big spenders')).toBeInTheDocument()
  expect(segmentationApi.customers).toHaveBeenCalledWith(
    expect.objectContaining({ sort: { key: 'monetary', direction: 'desc' } }),
  )
})

test('the segment and cluster filters and the search are sent to the server', async () => {
  renderWithProviders(<SegmentsPage />)
  const section = (await screen.findByRole('heading', { name: 'Customers' })).closest('section')

  fireEvent.change(within(section).getByLabelText('Segment'), { target: { value: 'Champions' } })
  await waitFor(() =>
    expect(segmentationApi.customers).toHaveBeenLastCalledWith(expect.objectContaining({ segment: 'Champions' })),
  )

  fireEvent.change(within(section).getByLabelText('Cluster'), { target: { value: '1' } })
  await waitFor(() =>
    expect(segmentationApi.customers).toHaveBeenLastCalledWith(
      expect.objectContaining({ segment: 'Champions', cluster: '1' }),
    ),
  )

  fireEvent.change(within(section).getByLabelText('Search'), { target: { value: 'ayse' } })
  await waitFor(() =>
    expect(segmentationApi.customers).toHaveBeenLastCalledWith(expect.objectContaining({ search: 'ayse' })),
  )
})

test('clicking the recency header sorts the customers on the server', async () => {
  renderWithProviders(<SegmentsPage />)
  await screen.findByText('Ayse Demir')

  fireEvent.click(screen.getByRole('button', { name: 'Recency (days)' }))

  await waitFor(() =>
    expect(segmentationApi.customers).toHaveBeenLastCalledWith(
      expect.objectContaining({ sort: { key: 'recencyDays', direction: 'asc' } }),
    ),
  )
})

test('administrators see the run button and analysts do not', async () => {
  const { unmount } = renderWithProviders(<SegmentsPage />)
  await screen.findByRole('table', { name: 'Segment summary' })
  expect(screen.getByRole('button', { name: 'Run segmentation' })).toBeInTheDocument()
  unmount()

  renderWithProviders(<SegmentsPage />, { user: ANALYST_USER })
  await screen.findByRole('table', { name: 'Segment summary' })
  expect(screen.queryByRole('button', { name: 'Run segmentation' })).not.toBeInTheDocument()
})

test('a run is followed every three seconds and the results load again when it finishes', async () => {
  jest.useFakeTimers()
  segmentationApi.getRun.mockResolvedValueOnce({ run: { ...RUN_RUNNING }, elbow: [], clusters: [] })
  renderWithProviders(<SegmentsPage />)
  await act(async () => {})

  fireEvent.click(screen.getByRole('button', { name: 'Run segmentation' }))
  await act(async () => {})
  expect(screen.getByRole('status')).toHaveTextContent('Segmentation run 9 is running.')
  expect(screen.getByRole('button', { name: 'Run segmentation' })).toBeDisabled()

  await act(async () => {
    jest.advanceTimersByTime(3000)
  })
  await act(async () => {})
  expect(segmentationApi.getRun).toHaveBeenCalledWith(9)
  expect(screen.getByRole('status')).toHaveTextContent('Segmentation run 9 is running.')

  await act(async () => {
    jest.advanceTimersByTime(3000)
  })
  await act(async () => {})
  expect(screen.getByRole('status')).toHaveTextContent('Segmentation run 9 finished. 950 customers were scored.')
  expect(segmentationApi.segments).toHaveBeenCalledTimes(2)
  expect(segmentationApi.clusters).toHaveBeenCalledTimes(2)
  // Three heat maps are loaded on every refresh.
  expect(segmentationApi.rfmGrid).toHaveBeenCalledTimes(6)
  expect(segmentationApi.comparison).toHaveBeenCalledTimes(2)
  expect(segmentationApi.changes).toHaveBeenCalledTimes(2)
  expect(segmentationApi.customers).toHaveBeenCalledTimes(2)
  expect(screen.getByRole('button', { name: 'Run segmentation' })).toBeEnabled()
})

test('a run that is refused because one is already running says so in plain words', async () => {
  segmentationApi.startRun.mockRejectedValue(
    Object.assign(new Error('Conflict'), { response: { status: 409, data: { detail: 'already running' } } }),
  )
  renderWithProviders(
    <>
      <SegmentsPage />
      <Toasts />
    </>,
  )
  await screen.findByRole('table', { name: 'Segment summary' })

  fireEvent.click(screen.getByRole('button', { name: 'Run segmentation' }))

  expect(await screen.findByText('A segmentation run is already in progress.')).toBeInTheDocument()
  expect(segmentationApi.getRun).not.toHaveBeenCalled()
})

test('the comparison table counts customers per segment and cluster and reports the agreement', async () => {
  renderWithProviders(<SegmentsPage />)

  const table = await screen.findByRole('table', { name: 'Customers by RFM segment and K-Means cluster' })
  const champions = within(table).getByText('Champions').closest('tr')
  expect(within(champions).getAllByRole('cell').map((cell) => cell.textContent)).toEqual(['150', '20'])
  expect(within(champions).getAllByRole('cell')[0]).toHaveClass('is-dominant')
  expect(within(champions).getAllByRole('cell')[1]).not.toHaveClass('is-dominant')

  const section = screen.getByRole('heading', { name: 'RFM segments against K-Means clusters' }).closest('section')
  expect(within(section).getByText('90%')).toBeInTheDocument()
  expect(within(section).getByText('30 / 300')).toBeInTheDocument()
  expect(within(section).getByText('0.612')).toBeInTheDocument()
  expect(within(section).getByText('0.41')).toBeInTheDocument()
})

test('the changes table shows the earlier and the later run with the difference', async () => {
  renderWithProviders(<SegmentsPage />)

  const table = await screen.findByRole('table', { name: 'RFM segments: before and after' })
  const champions = within(table).getByText('Champions').closest('tr')
  expect(within(champions).getAllByRole('cell').map((cell) => cell.textContent).slice(0, 3)).toEqual(['100', '130', '+30'])
  const clusters = screen.getByRole('table', { name: 'K-Means clusters: before and after' })
  expect(within(clusters).getByText('Dormant').closest('tr')).toHaveTextContent('-50')
})

test('the changes section explains what to do when only one run exists', async () => {
  segmentationApi.changes.mockResolvedValue({ ...CHANGES, previous: null })
  renderWithProviders(<SegmentsPage />)

  expect(await screen.findByText(/Only one run has finished/)).toBeInTheDocument()
})
