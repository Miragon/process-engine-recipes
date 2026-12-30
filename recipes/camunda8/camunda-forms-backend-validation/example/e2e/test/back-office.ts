import { expect, type APIResponse, type Browser, type Page } from '@playwright/test';

/** The pictures of the README, all as wide as the viewport of playwright.config.ts; `UPDATE_SCREENSHOT=1 ./e2e.sh` takes them. */
export const SCREENSHOTS = {
  /** Carl's form of Check credit rating with the decision approve; the picture at the top of the README. */
  creditCheck: '../../images/tasklist.png',
  /** Carl's task list with the open Check credit rating. */
  carlsTasks: '../../images/carl-tasks.png',
  /** Carl chose reject without a reason: form-js marks the field and does not submit. */
  reasonRequired: '../../images/carl-reason-required.png',
  /** Sarah's applications: one rejected with its reason, one with the contract sent. */
  sarahsApplications: '../../images/sarah-applications.png',
  /** Nina has no role: no task. */
  ninasTasks: '../../images/nina-tasks.png'
} as const;

/** The margin below the card of the page in a picture. */
const MARGIN_BELOW_CARD = 32;

/**
 * Takes the picture of the page as it is now, only with UPDATE_SCREENSHOT set: the full width of the viewport, from the
 * top bar down to the card of the page plus a small margin, without the empty rest.
 */
export async function screenshot(page: Page, picture: keyof typeof SCREENSHOTS): Promise<void> {
  if (process.env['UPDATE_SCREENSHOT']) {
    const card = await page.locator('main.page').boundingBox();
    expect(card, 'the card of the page').not.toBeNull();
    const width = page.viewportSize()?.width ?? 0;
    const height = Math.ceil((card?.y ?? 0) + (card?.height ?? 0) + MARGIN_BELOW_CARD);
    await page.screenshot({ path: SCREENSHOTS[picture], fullPage: true, clip: { x: 0, y: 0, width, height } });
  }
}

/** The demo users; the password is the user name. */
export type User = 'sarah' | 'carl' | 'nina';

/** A browser context per user, signed in through the login page. */
export async function signedIn(browser: Browser, user: User): Promise<Page> {
  const page = await (await browser.newContext()).newPage();
  await page.goto('/');
  await page.getByLabel('User', { exact: true }).fill(user);
  await page.getByLabel('Password', { exact: true }).fill(user);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByText(`${user} (`)).toBeVisible();
  return page;
}

export interface Application {
  bikeModel: string;
  employeeId: string;
  leaseTerm: string;
  monthlyRate: string;
}

/** Fills the start form like a sales person and returns the key of the process instance the backend started. */
export async function apply(page: Page, application: Application): Promise<string> {
  await page.getByRole('button', { name: 'New application' }).click();
  await expect(page.getByRole('heading', { name: 'New leasing application' })).toBeVisible();
  await page.getByLabel('Bike model').fill(application.bikeModel);
  await page.getByLabel('Employee ID').fill(application.employeeId);
  // A form-js select shows its value in a display element; its input is hidden.
  await page.locator('.fjs-form-field', { hasText: 'Lease term' }).getByText('Select', { exact: true }).click();
  await page.locator('.fjs-dropdownlist-item', { hasText: application.leaseTerm }).click();
  await page.getByLabel('Monthly rate (EUR)').fill(application.monthlyRate);
  const [response] = await Promise.all([
    page.waitForResponse((r) => r.url().endsWith('/api/applications') && r.request().method() === 'POST'),
    page.getByRole('button', { name: 'Submit application' }).click()
  ]);
  expect(response.status(), 'application started').toBe(201);
  const { processInstanceKey } = (await response.json()) as { processInstanceKey: string };
  await expect(page.getByRole('heading', { name: 'My applications' })).toBeVisible();
  return processInstanceKey;
}

/** The row of a table that belongs to the process instance. */
export function row(page: Page, processInstanceKey: string) {
  return page.getByRole('row').filter({ hasText: processInstanceKey });
}

/** My applications refreshes itself: wait for the status (and reason) of the application. */
export async function expectApplication(page: Page, key: string, status: string, reason = ''): Promise<void> {
  await page.getByRole('button', { name: 'My applications' }).click();
  await expect(row(page, key).getByRole('cell').nth(4)).toHaveText(status);
  await expect(row(page, key).getByRole('cell').nth(5)).toHaveText(reason);
}

/** The task search of the engine is eventually consistent: refresh the list until the task of the instance shows. */
export async function showTask(page: Page, processInstanceKey: string): Promise<void> {
  await page.getByRole('button', { name: 'Tasks', exact: true }).click();
  await expect(async () => {
    await page.getByRole('button', { name: 'Refresh' }).click();
    await expect(row(page, processInstanceKey)).toBeVisible({ timeout: 1_000 });
  }).toPass();
}

/** Shows the task of the instance in the list and opens its form. */
export async function openTask(page: Page, processInstanceKey: string): Promise<void> {
  await showTask(page, processInstanceKey);
  await row(page, processInstanceKey).getByRole('button', { name: 'Open' }).click();
  await expect(page.getByRole('heading', { name: 'Check credit rating' })).toBeVisible();
}

/** The key of the open task of the instance, as the API lists it for the user of the page. */
export async function taskKey(page: Page, processInstanceKey: string): Promise<string> {
  const tasks = (await (await page.request.get('/api/tasks')).json()) as { key: string; processInstanceKey: string }[];
  const task = tasks.find((candidate) => candidate.processInstanceKey === processInstanceKey);
  expect(task, 'task of the instance').toBeDefined();
  return task?.key ?? '';
}

/** A POST with the session and the CSRF token of the page, for what the form would never send. */
export async function postAs(page: Page, path: string, data: object): Promise<APIResponse> {
  const cookie = (await page.context().cookies()).find((candidate) => candidate.name === 'XSRF-TOKEN');
  return page.request.post(path, { data, headers: { 'X-XSRF-TOKEN': decodeURIComponent(cookie?.value ?? '') } });
}
