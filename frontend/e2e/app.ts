import { expect, test as base, type Page } from '@playwright/test'

/** The sample accounts (src/main/resources/sample-data) the tests log in as. */
export const people = {
  student: 'aysel.mammadli@sample.university.edu', // in MATH101-A
  accountingStudent: 'sabina.rzayeva@sample.university.edu', // in BUS210-A
  teacher: 'leyla.mammadova@sample.university.edu', // teaches MATH101-A
  accountingTeacher: 'elnur.hasanov@sample.university.edu', // teaches BUS210-A, where all work is graded
  admin: 'rauf.ismayilov@sample.university.edu',
  registrar: 'sevda.karimli@sample.university.edu',
}

export function samplePassword(): string {
  const password = process.env.SAMPLE_PASSWORD
  if (!password) throw new Error('Set SAMPLE_PASSWORD to the password the sample data was loaded with')
  return password
}

export async function login(page: Page, email: string, password: string) {
  await page.goto('/login')
  await page.getByLabel('Email').fill(email)
  await page.getByLabel('Password').fill(password)
  await page.getByRole('button', { name: 'Log in', exact: true }).click()
}

/** Everyone starts here: "Welcome, Aysel" for students and teachers, "Dashboard" for the office. */
export async function expectDashboard(page: Page) {
  await expect(page.getByRole('heading', { level: 1, name: /^(Welcome, |Dashboard$)/ })).toBeVisible()
}

/** Opens a page from the main menu, as a person would. */
export async function openMenu(page: Page, name: string) {
  await page.getByRole('navigation').getByRole('link', { name, exact: true }).click()
  await expect(page.getByRole('heading', { level: 1, name })).toBeVisible()
}

/**
 * `as(email)` gives a page where that person is logged in. Each person has a browser session of their own, so a
 * teacher and a student can work side by side. A script error on any of those pages fails the test.
 */
export const test = base.extend<{ as: (email: string) => Promise<Page> }>({
  as: async ({ browser }, provide) => {
    const contexts: { close: () => Promise<void> }[] = []
    const errors: string[] = []
    await provide(async (email) => {
      const context = await browser.newContext()
      contexts.push(context)
      const page = await context.newPage()
      page.on('pageerror', (e) => errors.push(`${email}: ${e.message}`))
      await login(page, email, samplePassword())
      await expectDashboard(page)
      return page
    })
    for (const context of contexts) await context.close()
    expect(errors, 'script errors on the pages').toEqual([])
  },
})

export { expect }
