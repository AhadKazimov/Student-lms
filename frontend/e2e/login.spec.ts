import { expect, expectDashboard, login, openMenu, people, samplePassword, test } from './app'

test('a wrong password is refused, the right one opens the dashboard, and logging out closes it', async ({ page }) => {
  await login(page, people.student, 'not-the-password')
  await expect(page.getByRole('alert')).toBeVisible()
  await expect(page).toHaveURL(/\/login/)

  await login(page, people.student, samplePassword())
  await expectDashboard(page)

  await page.getByRole('button', { name: 'Log out' }).click()
  await page.goto('/transcript')
  await expect(page).toHaveURL(/\/login/)
})

test('a student cannot open the admin screens', async ({ as }) => {
  const student = await as(people.student)
  await expect(student.getByRole('navigation').getByRole('link', { name: 'Users' })).toHaveCount(0)
  await student.goto('/admin/users')
  await expectDashboard(student)
})

test('a registrar creates a student, who logs in with the one-time code and chooses a password', async ({ as, page }) => {
  const registrar = await as(people.registrar)
  await openMenu(registrar, 'Users')
  await registrar.getByRole('button', { name: 'New student' }).click()
  const email = `browser.test.${Date.now()}@sample.university.edu`
  await registrar.getByLabel('First name').fill('Browser')
  await registrar.getByLabel('Last name').fill('Tester')
  await registrar.getByLabel('Email', { exact: true }).fill(email)
  await registrar.getByLabel('University number').fill(`BT-${Date.now()}`)
  await registrar.getByLabel('Specialization').selectOption({ index: 1 })
  await registrar.getByLabel('Admission year').fill('2026')
  await registrar.getByRole('button', { name: 'Create account' }).click()
  const notice = registrar.getByRole('status').filter({ hasText: 'One-time login code for Browser Tester' })
  const code = await notice.locator('.code').innerText()

  await login(page, email, code)
  await expect(page.getByRole('heading', { name: 'Choose a new password' })).toBeVisible()
  const own = `own-${crypto.randomUUID()}`
  await page.getByLabel('New password', { exact: true }).fill(own)
  await page.getByLabel('New password again').fill(own)
  await page.getByRole('button', { name: 'Save and continue' }).click()
  await expectDashboard(page)

  // The code worked once; from now on it is the new password.
  await page.getByRole('button', { name: 'Log out' }).click()
  await login(page, email, code)
  await expect(page.getByRole('alert')).toBeVisible()
  await login(page, email, own)
  await expectDashboard(page)
})
