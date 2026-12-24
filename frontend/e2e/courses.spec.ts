import { expect, openMenu, people, test } from './app'

test('a student enrolls in a course of the next semester and drops it again', async ({ as }) => {
  const student = await as(people.student)
  await openMenu(student, 'Enroll')
  // This semester's CS201-A is full, so only next semester's is left.
  // The filter lives in the address, so the tick follows a moment after the click.
  const joinable = student.getByLabel('Only sections I can join')
  await joinable.click()
  await expect(joinable).toBeChecked()
  const card = student.getByRole('article', { name: 'CS201 Section A' })
  await expect(card).toHaveCount(1)
  await card.getByRole('button', { name: /^Enroll/ }).click()
  await card.getByRole('group', { name: /^Enroll in CS201 Section A\?/ }).getByRole('button', { name: 'Enroll', exact: true }).click()

  await openMenu(student, 'My courses')
  await student.getByRole('link', { name: /CS201/ }).click()
  await student.getByRole('button', { name: 'Drop course' }).click()
  await student.getByRole('group', { name: /^Drop this course\?/ }).getByRole('button', { name: 'Drop course' }).click()

  await openMenu(student, 'My courses')
  await expect(student.getByRole('link', { name: /CS201/ })).toContainText('Dropped')
})

test('a message reaches the other person, who can answer', async ({ as }) => {
  const student = await as(people.student)
  const teacher = await as(people.teacher)
  await openMenu(student, 'Messages')
  await student.getByLabel('New message to').fill('Leyla')
  await student.getByRole('button', { name: 'Leyla Mammadova' }).click()
  await student.getByRole('textbox', { name: 'Message' }).fill('When is the final exam?')
  await student.getByRole('button', { name: 'Send' }).click()
  await expect(student.locator('.bubble', { hasText: 'When is the final exam?' })).toBeVisible()

  await openMenu(teacher, 'Messages')
  await teacher.getByRole('link', { name: /Aysel Mammadli/ }).click()
  await expect(teacher.locator('.bubble', { hasText: 'When is the final exam?' })).toBeVisible()
  await teacher.getByRole('textbox', { name: 'Message' }).fill('On Monday at ten.')
  await teacher.getByRole('button', { name: 'Send' }).click()

  // Without reloading: an open conversation looks for new messages by itself.
  await expect(student.locator('.bubble', { hasText: 'On Monday at ten.' })).toBeVisible({ timeout: 15_000 })
})
