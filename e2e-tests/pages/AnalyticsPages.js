const { By } = require('selenium-webdriver')
const config = require('../config')
const { AppShell } = require('./AppShell')
const { literal } = require('../support/finders')
const { waitFor, waitForVisible, waitForAbsent } = require('../support/waits')

/** Sales overview page (/analytics/sales), open to every role. */
class SalesOverviewPage {
  constructor(driver) {
    this.driver = driver
  }

  async open() {
    await this.driver.get(`${config.baseUrl}/analytics/sales`)
    await waitForVisible(this.driver, By.xpath("//main//h1[normalize-space(.)='Sales overview']"))
  }

  async waitForKpis() {
    return waitFor(
      this.driver,
      async () => (await this.driver.findElements(By.css('.kpi-grid .kpi-card .kpi-value'))).length >= 4,
      'the KPI cards',
    )
  }

  /** Map of KPI label to its displayed value. */
  async kpiValues() {
    const cards = await this.driver.findElements(By.css('.kpi-grid .kpi-card'))
    const result = {}
    for (const card of cards) {
      const label = (await (await card.findElement(By.css('.kpi-label'))).getText()).trim()
      result[label] = (await (await card.findElement(By.css('.kpi-value'))).getText()).trim()
    }
    return result
  }

  async waitForRevenueChange(previous) {
    return waitFor(
      this.driver,
      async () => {
        const revenue = (await this.kpiValues()).Revenue
        return revenue && revenue !== previous ? revenue : false
      },
      `the revenue KPI to change from ${previous}`,
    )
  }

  async choosePreset(label) {
    const button = await waitForVisible(
      this.driver,
      By.xpath(`//div[contains(@class,'filter-fields')]//div[@role='group']//button[normalize-space(.)=${literal(label)}]`),
    )
    await button.click()
    await waitFor(this.driver, async () => (await button.getAttribute('aria-pressed')) === 'true', `${label} to be pressed`)
  }

  async chooseGranularity(label) {
    const button = await waitForVisible(
      this.driver,
      By.xpath(`//div[@role='group'][@aria-label='Granularity']//button[normalize-space(.)=${literal(label)}]`),
    )
    await button.click()
    await waitFor(this.driver, async () => (await button.getAttribute('aria-pressed')) === 'true', `${label} granularity`)
  }

  async trendSummary() {
    return waitFor(
      this.driver,
      async () => {
        const matches = await this.driver.findElements(By.xpath("//section[contains(@class,'widget')][.//h2[normalize-space(.)='Sales trend']]//*[contains(@aria-label,'Revenue by')]"))
        return matches.length > 0 ? matches[0].getAttribute('aria-label') : false
      },
      'the sales trend summary',
    )
  }

  async widgetTitles() {
    const titles = await this.driver.findElements(By.css('.widget-title'))
    return Promise.all(titles.map((title) => title.getText()))
  }

  async waitForWidgetTitle(title) {
    return waitFor(this.driver, async () => (await this.widgetTitles()).includes(title), `widget "${title}"`)
  }

  async toggleChartTable() {
    const toggle = await waitForVisible(this.driver, By.css('.chart-table-toggle'))
    await toggle.click()
  }
}

module.exports = { SalesOverviewPage, waitForAbsent }
