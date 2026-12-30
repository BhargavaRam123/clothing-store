import { expect, Page, test } from '@playwright/test';

const ADMIN_EMAIL = process.env['STORE_SETUP_ADMIN_EMAIL']!;
const ADMIN_PASSWORD = process.env['STORE_SETUP_ADMIN_PASSWORD']!;
// A one-pixel PNG.
const IMAGE = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==',
  'base64',
);

async function login(page: Page, email: string, password: string): Promise<void> {
  await page.goto('/login');
  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Password').fill(password);
  await page.getByRole('button', { name: 'Log in' }).click();
}

test('an admin publishes a shirt and a visitor finds it', async ({ page, browser }) => {
  const name = `Linen Shirt ${Date.now()}`;
  await login(page, ADMIN_EMAIL, ADMIN_PASSWORD);
  await page.getByRole('link', { name: 'Add a product' }).click();
  await page.getByLabel('Name').fill(name);
  await page.getByLabel('Description').fill('Cool in summer');
  await page.getByLabel('Price in rupees').fill('1499.50');
  await page.getByRole('button', { name: 'Create draft' }).click();
  await expect(page.getByRole('heading', { name })).toBeVisible();

  await page.getByRole('button', { name: 'Publish' }).click();
  await expect(page.getByRole('alert')).toContainText('Add at least one size and one image');

  await page.getByLabel('Size', { exact: true }).fill('M');
  await page.getByLabel('Colour', { exact: true }).fill('Blue');
  await page.getByLabel('Stock', { exact: true }).fill('3');
  await page.getByRole('button', { name: 'Add size' }).click();
  await expect(page.getByRole('status')).toHaveText('Size added.');

  await page.getByLabel('JPEG or PNG').setInputFiles({
    name: 'shirt.png',
    mimeType: 'image/png',
    buffer: IMAGE,
  });
  await page.getByLabel('Describe the image').fill('A folded blue shirt');
  await page.getByRole('button', { name: 'Add image' }).click();
  await expect(page.getByRole('status')).toHaveText('Image added.');
  await page.getByRole('button', { name: 'Publish' }).click();
  await expect(page.getByRole('heading', { name: 'Status: Active' })).toBeVisible();

  const visitor = await (await browser.newContext()).newPage();
  await visitor.goto('/');
  await visitor.getByLabel('Search').fill(name);
  await visitor.getByRole('button', { name: 'Show' }).click();
  await visitor.getByRole('link', { name }).click();
  await expect(visitor.getByRole('heading', { name })).toBeVisible();
  await expect(visitor.getByText('₹1,499.50')).toBeVisible();
  const image = visitor.getByAltText('A folded blue shirt');
  await expect(image).toBeVisible();
  expect(await image.evaluate((img: HTMLImageElement) => img.naturalWidth)).toBeGreaterThan(0);
});

test('a customer signs up, stays logged in, cannot open the admin area, and logs out', async ({
  page,
}) => {
  const email = `customer-${Date.now()}@example.com`;
  await page.goto('/register');
  await page.getByLabel('Full name').fill('Asha Rao');
  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Password').fill('correct+horse&battery');
  await page.getByRole('button', { name: 'Create account' }).click();
  await expect(page.getByText('Hi, Asha Rao')).toBeVisible();

  await page.reload();
  await expect(page.getByText('Hi, Asha Rao')).toBeVisible();
  await page.goto('/admin');
  await expect(page).toHaveURL('/');
  expect((await page.request.get('/api/v1/admin/products')).status()).toBe(403);

  await page.getByRole('button', { name: 'Log out' }).click();
  await expect(page.getByRole('link', { name: 'Log in' })).toBeVisible();

  await login(page, email, 'wrong-password');
  await expect(page.getByRole('alert')).toContainText('incorrect');
  await page.getByLabel('Password').fill('correct+horse&battery');
  await page.getByRole('button', { name: 'Log in' }).click();
  await expect(page.getByText('Hi, Asha Rao')).toBeVisible();
});
