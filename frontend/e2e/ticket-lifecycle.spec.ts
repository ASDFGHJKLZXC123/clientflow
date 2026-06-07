/**
 * Serial E2E scenario covering the core ClientFlow ticket lifecycle:
 *   1. Client logs in and creates a ticket
 *   2. Manager assigns the ticket to staff
 *   3. Staff logs in, adds an internal note and a client-visible update
 *   4. Client verifies they see the public update but NOT the internal note
 *   5. Manager generates a weekly report that includes the public update
 *      and excludes the internal note
 *
 * Assumes the backend + frontend dev server are already running with seeded
 * demo accounts. Set PLAYWRIGHT_BASE_URL to override the default.
 */

import { test, expect, type Page } from '@playwright/test';

// -- seeded demo credentials -------------------------------------------------
const CLIENT_EMAIL   = 'client@acme.test';
const STAFF_EMAIL    = 'staff@acme.test';
const MANAGER_EMAIL  = 'manager@acme.test';
const DEMO_PASSWORD  = 'Password123!';

// unique strings so parallel/repeated runs don't collide
const RUN_ID          = Date.now().toString(36);
const TICKET_TITLE    = `E2E Ticket ${RUN_ID}`;
const PUBLIC_UPDATE   = `Public update ${RUN_ID}`;
const INTERNAL_NOTE   = `Internal note ${RUN_ID} - staff eyes only`;

// -- shared state across test steps ------------------------------------------
let ticketUrl = '';

// -- helpers -----------------------------------------------------------------
async function login(page: Page, email: string) {
  await page.goto('/login');
  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Password').fill(DEMO_PASSWORD);
  await page.getByRole('button', { name: /sign in/i }).click();
  await page.waitForURL((url) => !url.pathname.endsWith('/login'), { timeout: 10_000 });
}

/** Select an option in a MUI Select combobox identified by its label text. */
async function muiSelect(page: Page, labelText: string | RegExp, optionText: string | RegExp) {
  const combo = page.getByRole('combobox', { name: labelText });
  await expect(combo).toBeVisible({ timeout: 10_000 });
  await combo.click();
  await page.getByRole('option', { name: optionText }).click();
}

/**
 * Post a comment with the given visibility radio and body text.
 * Asserts the radio is checked before submitting, then verifies both the
 * body text and the visibility chip label appear on the page.
 *
 * visibilityLabel must be the exact chip/radio label: "Internal note" or "Client visible".
 */
async function postComment(page: Page, visibilityLabel: string, body: string) {
  const radio = page.getByRole('radio', { name: visibilityLabel });
  await expect(radio).toBeVisible({ timeout: 10_000 });
  await radio.check();
  await expect(radio).toBeChecked({ timeout: 5_000 });

  const box = page.getByLabel(/add a comment/i);
  await box.clear();
  await box.fill(body);

  await page.getByRole('button', { name: /post comment/i }).click();

  // Wait for the body text to appear in the rendered comment list
  await expect(page.getByText(body)).toBeVisible({ timeout: 10_000 });

  // Verify the visibility chip is present in the same rendered comment.
  // The comment Box wraps both the Chip and the body Typography as children,
  // so we can find the ancestor Box that contains both texts.
  const commentBox = page.locator('div').filter({ hasText: new RegExp(visibilityLabel) }).filter({ hasText: body });
  await expect(commentBox.first()).toBeVisible({ timeout: 5_000 });
}

// -- test steps (serial) -----------------------------------------------------

test.describe.configure({ mode: 'serial' });

test('1. client logs in and creates a ticket', async ({ page }) => {
  await login(page, CLIENT_EMAIL);
  await page.goto('/tickets/new');

  await page.getByLabel('Title').fill(TICKET_TITLE);
  await page.getByLabel('Description').fill(`Created by E2E run ${RUN_ID}`);

  await muiSelect(page, 'Category', 'Support');
  await muiSelect(page, 'Priority', /medium/i);

  await page.getByRole('button', { name: /submit ticket/i }).click();

  // Should redirect to a real ticket detail page (UUID, not /tickets/new)
  await page.waitForURL(/\/tickets\/[0-9a-f-]{36}$/i, { timeout: 15_000 });
  ticketUrl = page.url();
  expect(ticketUrl).toBeTruthy();
  expect(ticketUrl).not.toMatch(/\/tickets\/new$/i);

  await expect(page.getByRole('heading', { level: 1 })).toContainText(TICKET_TITLE);
});

test('2. manager triages and assigns the ticket to staff', async ({ page }) => {
  await login(page, MANAGER_EMAIL);
  await page.goto(ticketUrl);
  await page.waitForLoadState('networkidle');

  // canAssign is true for NEW and TRIAGED status; the assign dropdown only
  // renders once orgUsers has loaded from the API, so wait generously.
  await muiSelect(page, /assign to/i, /staff/i);
  await page.getByRole('button', { name: /^assign$/i }).click();

  // Assignee field should update to show staff email
  await expect(page.getByText(/staff@acme\.test/i)).toBeVisible({ timeout: 10_000 });
});

test('3. staff adds internal note and public update', async ({ page }) => {
  await login(page, STAFF_EMAIL);
  await page.goto(ticketUrl);
  await page.waitForLoadState('networkidle');

  // Move ticket to IN_PROGRESS if in ASSIGNED state
  const moveCombo = page.getByRole('combobox', { name: /move to status/i });
  if (await moveCombo.isVisible({ timeout: 5_000 }).catch(() => false)) {
    await moveCombo.click();
    const inProgressOpt = page.getByRole('option', { name: /in progress/i });
    if (await inProgressOpt.isVisible({ timeout: 3_000 }).catch(() => false)) {
      await inProgressOpt.click();
      await page.getByRole('button', { name: /update status/i }).click();
      await page.waitForLoadState('networkidle');
    } else {
      await page.keyboard.press('Escape');
    }
  }

  // Post internal note, then verify the chip label confirms it was saved as internal
  await postComment(page, 'Internal note', INTERNAL_NOTE);

  // Post client-visible update, then verify the chip label says "Client visible"
  // before the client step relies on it being visible to the client
  await postComment(page, 'Client visible', PUBLIC_UPDATE);
});

test('4. client sees public update but NOT internal note', async ({ page }) => {
  await login(page, CLIENT_EMAIL);
  await page.goto(ticketUrl);
  await page.waitForLoadState('networkidle');

  // Client should see the public comment
  await expect(page.getByText(PUBLIC_UPDATE)).toBeVisible({ timeout: 10_000 });

  // Client must NOT see the internal note text anywhere on the page
  await expect(page.getByText(INTERNAL_NOTE)).not.toBeVisible();
});

test('5. manager generates weekly report containing public update', async ({ page }) => {
  await login(page, MANAGER_EMAIL);
  await page.goto('/reports/weekly');
  await page.waitForLoadState('networkidle');

  // Select the client -- wait for the dropdown to populate
  await muiSelect(page, /client/i, /client/i);

  // Period start/end are already defaulted to last 7 days in the UI
  await page.getByRole('button', { name: /generate weekly report/i }).click();

  // Report Markdown preview should appear
  const preview = page.getByLabel(/report markdown preview/i);
  await expect(preview).toBeVisible({ timeout: 20_000 });

  const markdown = await preview.textContent() ?? '';

  // Public update should appear in the report
  expect(markdown).toContain(PUBLIC_UPDATE);

  // Internal note must NOT appear in the report
  expect(markdown).not.toContain(INTERNAL_NOTE);
});
