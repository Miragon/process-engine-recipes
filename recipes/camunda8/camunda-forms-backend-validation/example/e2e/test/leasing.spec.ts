import { expect, test } from '@playwright/test';
import {
  apply,
  expectApplication,
  openTask,
  postAs,
  row,
  screenshot,
  showTask,
  signedIn,
  taskKey,
  type Application
} from './back-office.ts';

const BIKE: Application = {
  bikeModel: 'Cargo bike Long John',
  employeeId: 'E12345',
  leaseTerm: '36 months',
  monthlyRate: '89.90'
};
const REASON = 'The employer does not take part in bike leasing.';

test('a credit officer rejects with a reason, and the sales person sees why', async ({ browser }) => {
  const sarah = await signedIn(browser, 'sarah');
  const application = await apply(sarah, BIKE);
  await expectApplication(sarah, application, 'In credit check');

  const carl = await signedIn(browser, 'carl');
  await showTask(carl, application);
  await screenshot(carl, 'carlsTasks');
  await openTask(carl, application);
  await expect(carl.getByLabel('Bike model')).toHaveValue(BIKE.bikeModel);
  await expect(carl.getByLabel('Reason for the rejection')).toBeHidden();
  await carl.getByLabel('Reject the application').check();
  await expect(carl.getByLabel('Reason for the rejection')).toBeVisible();

  // Without a reason form-js refuses to submit; a client that sends it anyway gets the backend's violation.
  await carl.getByRole('button', { name: 'Submit decision' }).click();
  await expect(carl.getByText('Field is required.')).toBeVisible();
  await screenshot(carl, 'reasonRequired');
  const key = await taskKey(carl, application);
  const refused = await postAs(carl, `/api/tasks/${key}/form`, { creditDecision: 'reject' });
  expect(refused.status()).toBe(400);
  expect(((await refused.json()) as { violations: unknown[] }).violations).toEqual([
    { field: 'rejectionReason', code: 'required', params: {} }
  ]);

  await carl.getByLabel('Reason for the rejection').fill(REASON);
  await carl.getByRole('button', { name: 'Submit decision' }).click();
  await expect(carl.getByRole('heading', { name: 'Tasks' })).toBeVisible();
  await expect(row(carl, application)).toBeHidden();

  await expectApplication(sarah, application, 'Rejected', REASON);
});

test('an approved application gets a contract, and no other role sees its task', async ({ browser }) => {
  const sarah = await signedIn(browser, 'sarah');
  const application = await apply(sarah, { ...BIKE, bikeModel: 'Gravel bike', leaseTerm: '24 months' });

  const carl = await signedIn(browser, 'carl');
  await openTask(carl, application);
  const key = await taskKey(carl, application);

  // Nina has no role, Sarah another one: neither sees the task, and its key leads nowhere.
  const nina = await signedIn(browser, 'nina');
  await expect(nina.getByText('No open tasks for your roles.')).toBeVisible();
  await screenshot(nina, 'ninasTasks');
  expect((await nina.request.get(`/api/tasks/${key}/form`)).status()).toBe(404);
  expect((await postAs(nina, `/api/tasks/${key}/form`, { creditDecision: 'approve' })).status()).toBe(404);
  expect((await sarah.request.get(`/api/tasks/${key}/form`)).status()).toBe(404);

  // A value the form does not offer is refused before the engine sees it.
  const refused = await postAs(carl, `/api/tasks/${key}/form`, { creditDecision: 'approved' });
  expect(refused.status()).toBe(400);

  await carl.getByLabel('Approve the application').check();
  await screenshot(carl, 'creditCheck');
  await carl.getByRole('button', { name: 'Submit decision' }).click();
  await expect(row(carl, application)).toBeHidden();

  await expectApplication(sarah, application, 'Contract sent');
  if (process.env['UPDATE_SCREENSHOT']) {
    // The picture shows the rejection of the first test next to this contract.
    await expect(sarah.getByRole('cell', { name: 'Rejected', exact: true })).toBeVisible();
  }
  await screenshot(sarah, 'sarahsApplications');
});
