import { expect, Page, test } from '@playwright/test';

const ADMIN_EMAIL = process.env['STORE_SETUP_ADMIN_EMAIL']!;
const ADMIN_PASSWORD = process.env['STORE_SETUP_ADMIN_PASSWORD']!;

/** A picture as large as a phone photo, drawn by the browser. */
async function photo(page: Page): Promise<Buffer> {
  const url = await page.evaluate(() => {
    const canvas = document.createElement('canvas');
    canvas.width = 3000;
    canvas.height = 4000;
    const context = canvas.getContext('2d')!;
    context.fillStyle = 'steelblue';
    context.fillRect(0, 0, 3000, 4000);
    return canvas.toDataURL('image/png');
  });
  return Buffer.from(url.split(',')[1], 'base64');
}

async function login(page: Page, email: string, password: string): Promise<void> {
  await page.goto('/login');
  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Password').fill(password);
  await page.getByRole('button', { name: 'Log in' }).click();
}

test('an admin publishes a shirt and a customer orders it', async ({ page, browser }) => {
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
    buffer: await photo(page),
  });
  await page.getByLabel('Describe the image').fill('A folded blue shirt');
  await page.getByRole('button', { name: 'Add image' }).click();
  await expect(page.getByRole('status')).toHaveText('Image added.');
  await page.getByRole('button', { name: 'Publish' }).click();
  await expect(page.getByRole('heading', { name: 'Status: Active' })).toBeVisible();

  const visitor = await (await browser.newContext()).newPage();
  await visitor.goto('/');
  await visitor.getByLabel('Search').fill(name);
  await visitor.getByRole('button', { name: 'Search' }).click();
  await visitor.getByRole('link', { name }).click();
  await expect(visitor.getByRole('heading', { name })).toBeVisible();
  await expect(visitor.getByText('₹1,499.50')).toBeVisible();
  const image = visitor.getByAltText('A folded blue shirt');
  await expect(image).toBeVisible();
  expect(
    await image.evaluate((img: HTMLImageElement) => [img.naturalWidth, img.naturalHeight]),
  ).toEqual([1200, 1600]);

  await test.step('the visitor fills a cart, signs up and orders', async () => {
    await visitor.getByRole('button', { name: 'M', exact: true }).click();
    await visitor.getByRole('button', { name: 'Add to cart' }).click();
    await visitor.getByRole('link', { name: 'See your cart' }).click();
    await visitor.getByLabel(`Quantity of ${name}`).selectOption('2');
    await expect(visitor.getByLabel('Summary').getByText('₹2,999')).toBeVisible();
    await visitor.getByRole('link', { name: 'Check out' }).click();

    await visitor.getByRole('link', { name: 'Create an account' }).click();
    await visitor.getByLabel('Full name').fill('Asha Rao');
    await visitor.getByLabel('Email').fill(`buyer-${Date.now()}@example.com`);
    await visitor.getByLabel('Password').fill('correct+horse&battery');
    await visitor.getByRole('button', { name: 'Create account' }).click();
    await expect(visitor.getByRole('heading', { name: 'Check out' })).toBeVisible();

    await visitor.getByLabel('Full name').fill('Asha Rao');
    await visitor.getByLabel('Mobile number').fill('9876543210');
    await visitor.getByLabel('House and street').fill('12 MG Road');
    await visitor.getByLabel('City').fill('Bengaluru');
    await visitor.getByLabel('State').selectOption('Karnataka');
    await visitor.getByLabel('PIN code').fill('560001');
    await visitor.getByRole('button', { name: 'Place order' }).click();
    await expect(visitor.getByRole('heading', { name: /^Order CS-/ })).toBeVisible();
    await expect(visitor.getByRole('status')).toContainText('Awaiting payment');
    await expect(visitor.getByRole('link', { name: 'Cart (0)' })).toBeVisible();
  });

  await test.step('the admin sees the order and the stock it reserved', async () => {
    await page.reload();
    const row = page.getByRole('row', { name: /^M Blue/ });
    await expect(row.getByRole('cell').nth(2)).toHaveText('1');
    await page.goto('/admin/orders');
    await expect(page.getByRole('cell', { name: 'Asha Rao' }).first()).toBeVisible();
  });

  await test.step('the customer closes the payment window, fails once and then pays', async () => {
    await visitor.getByRole('button', { name: 'Pay ₹2,999' }).click();
    await visitor.getByRole('dialog').getByRole('button', { name: 'Close' }).click();
    await expect(visitor.getByText('You have not paid yet')).toBeVisible();
    await visitor.getByRole('button', { name: 'Pay ₹2,999' }).click();
    await visitor.getByRole('button', { name: 'Fail the payment' }).click();
    await visitor.getByRole('button', { name: 'Pay successfully' }).click();
    await expect(visitor.getByRole('status')).toContainText('Paid');
  });

  await test.step('the admin packs, ships and delivers it', async () => {
    await page.goto('/admin/orders?status=PAID');
    await page
      .getByRole('row', { name: /Asha Rao/ })
      .getByRole('link')
      .click();
    for (const step of ['packed', 'shipped', 'delivered']) {
      await page.getByRole('button', { name: `Mark as ${step}` }).click();
    }
    await expect(page.getByRole('status')).toContainText('Delivered');
    await visitor.reload();
    await expect(visitor.getByRole('status')).toContainText('Delivered');
  });

  await test.step('cancelling another order returns its stock', async () => {
    await visitor.goto('/');
    await visitor.getByLabel('Search').fill(name);
    await visitor.getByRole('button', { name: 'Search' }).click();
    await visitor.getByRole('link', { name }).click();
    await visitor.getByRole('button', { name: 'M', exact: true }).click();
    await visitor.getByRole('button', { name: 'Add to cart' }).click();
    await visitor.goto('/checkout');
    await visitor.getByLabel('Full name').fill('Asha Rao');
    await visitor.getByLabel('Mobile number').fill('9876543210');
    await visitor.getByLabel('House and street').fill('12 MG Road');
    await visitor.getByLabel('City').fill('Bengaluru');
    await visitor.getByLabel('State').selectOption('Karnataka');
    await visitor.getByLabel('PIN code').fill('560001');
    await visitor.getByRole('button', { name: 'Place order' }).click();
    visitor.on('dialog', (dialog) => void dialog.accept());
    await visitor.getByRole('button', { name: 'Cancel order' }).click();
    await expect(visitor.getByRole('status')).toContainText('Cancelled');
    await visitor.goto('/');
    await visitor.getByLabel('Search').fill(name);
    await visitor.getByRole('button', { name: 'Search' }).click();
    await expect(visitor.getByText('Sold out')).toHaveCount(0);
  });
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

test('a visitor continues with Google and lands where they were going', async ({ page }) => {
  const email = `google-${Date.now()}@gmail.com`;
  await page.goto('/orders');
  await page.getByRole('link', { name: 'Continue with Google' }).click();
  await expect(page.getByRole('heading', { name: 'Pretend Google' })).toBeVisible();
  await page.getByRole('button', { name: 'Cancel' }).click();
  await expect(page.getByRole('heading', { name: 'Log in' })).toBeVisible();

  await page.goto('/orders');
  await page.getByRole('link', { name: 'Continue with Google' }).click();
  await page.getByLabel('Name').fill('Ravi Kumar');
  await page.getByLabel('Email').fill(email);
  await page.getByRole('button', { name: 'Continue' }).click();
  await expect(page).toHaveURL('/orders');
  await expect(page.getByText('Hi, Ravi Kumar')).toBeVisible();

  await page.reload();
  await expect(page.getByText('Hi, Ravi Kumar')).toBeVisible();
  await page.getByRole('button', { name: 'Log out' }).click();
  await expect(page.getByRole('link', { name: 'Log in' })).toBeVisible();
  await login(page, email, 'some-long-password');
  await expect(page.getByRole('alert')).toContainText('incorrect');
});
