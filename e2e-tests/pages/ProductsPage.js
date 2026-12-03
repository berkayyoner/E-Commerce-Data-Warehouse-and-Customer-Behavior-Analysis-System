const { By } = require('selenium-webdriver')
const { AppShell } = require('./AppShell')
const { DataTable } = require('./DataTable')
const { buttonByText, fieldByLabel, literal } = require('../support/finders')
const { waitForVisible, waitForAbsent, waitFor } = require('../support/waits')

/** Products page of the console: the catalog view. */
class ProductsPage {
  constructor(driver) {
    this.driver = driver
    this.table = new DataTable(driver)
    this.shell = new AppShell(driver)
  }

  async openFromSidebar() {
    const link = await this.shell.sidebarLinkByLabel('Products')
    await link.click()
    await waitForVisible(this.driver, By.xpath("//h1[normalize-space(.)='Products']"))
  }

  /** Opens the create dialog. The button is pressed again until the dialog appears, as the page may still be loading. */
  async openCreateModal() {
    await waitFor(
      this.driver,
      async () => {
        if ((await this.driver.findElements(By.css('.modal[role="dialog"]'))).length > 0) {
          return true
        }
        await (await this.table.createButton()).click()
        return false
      },
      'the create dialog to open',
    )
    return waitForVisible(this.driver, By.css('.modal[role="dialog"]'))
  }

  async fillProduct({ name, price, category, brand }) {
    await (await waitForVisible(this.driver, fieldByLabel('Name'))).sendKeys(name)
    await (await waitForVisible(this.driver, fieldByLabel('Price'))).sendKeys(price)
    await (await waitForVisible(this.driver, fieldByLabel('Category'))).sendKeys(category)
    await (await waitForVisible(this.driver, fieldByLabel('Brand'))).sendKeys(brand)
  }

  async submitModal(label) {
    const button = await waitForVisible(
      this.driver,
      By.xpath(`//div[@role="dialog"]//button[@type="submit"][normalize-space(.)=${literal(label)}]`),
    )
    await button.click()
  }

  async waitForModalClosed() {
    return waitForAbsent(this.driver, By.css('.modal[role="dialog"]'))
  }

  async waitForToast(kind, text) {
    return waitFor(
      this.driver,
      async () => {
        for (const toast of await this.driver.findElements(By.css(`.toast-${kind}`))) {
          if ((await toast.getText()).includes(text)) {
            return true
          }
        }
        return false
      },
      `${kind} toast "${text}"`,
    )
  }

  async clickDeleteOnRow(text) {
    const row = await this.table.waitForRowWith(text)
    await row.findElement(By.css('button[aria-label="Delete product"]')).click()
    const confirm = await waitForVisible(this.driver, By.xpath('//div[@role="dialog"]//button[contains(@class,"button-danger")]'))
    return confirm
  }

  async confirmDelete() {
    const confirm = await waitForVisible(this.driver, By.xpath('//div[@role="dialog"]//button[contains(@class,"button-danger")]'))
    await confirm.click()
  }

  async cancelDialog() {
    const cancel = await waitForVisible(this.driver, By.xpath('//div[@role="dialog"]//button[normalize-space(.)="Cancel"]'))
    await cancel.click()
  }
}

module.exports = { ProductsPage }
