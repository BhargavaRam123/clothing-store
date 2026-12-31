import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { AdminProductEdit } from './admin-product-edit';
import { AdminProductList } from './admin-product-list';
import { AdminProduct } from './admin-products.service';

const BASE = '/api/v1/admin/products';
const draft: AdminProduct = {
  id: 'p1',
  slug: 'linen-shirt-1',
  name: 'Linen Shirt',
  description: 'Cool in summer',
  category: 'SHIRTS',
  pricePaise: 149950,
  status: 'DRAFT',
  version: 3,
  images: [{ id: 'i1', url: '/api/v1/images/1', alt: 'A folded shirt' }],
  variants: [{ id: 'v1', size: 'M', colour: 'Blue', stock: 5 }],
};

let http: HttpTestingController;
let harness: RouterTestingHarness;

async function open(url: string): Promise<void> {
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      provideRouter([
        { path: 'admin', component: AdminProductList },
        { path: 'admin/products/new', component: AdminProductEdit },
        { path: 'admin/products/:id', component: AdminProductEdit },
      ]),
    ],
  });
  http = TestBed.inject(HttpTestingController);
  harness = await RouterTestingHarness.create(url);
}

async function openDraft(product = draft): Promise<void> {
  await open('/admin/products/p1');
  await answer('GET', `${BASE}/p1`, product);
}

async function answer(method: string, url: string, body: object | null): Promise<unknown> {
  const request = http.expectOne({ method, url });
  request.flush(body);
  await harness.fixture.whenStable();
  return request.request.body;
}

async function refuse(url: string, status: number, body: object | null): Promise<void> {
  http.expectOne(url).flush(body, { status, statusText: 'x' });
  await harness.fixture.whenStable();
}

const page = () => harness.routeNativeElement!.parentElement!;
const text = () => page().textContent.replace(/\s+/g, ' ');
const find = <T extends HTMLElement>(selector: string) => page().querySelector<T>(selector)!;

function type(selector: string, value: string): void {
  const input = find<HTMLInputElement>(selector);
  input.value = value;
  input.dispatchEvent(new Event('input'));
}

async function submit(selector: string): Promise<void> {
  find(selector).dispatchEvent(new Event('submit', { cancelable: true }));
  await harness.fixture.whenStable();
}

async function click(label: string): Promise<void> {
  [...page().querySelectorAll('button')].find((b) => b.textContent.trim() === label)!.click();
  await harness.fixture.whenStable();
}

describe('AdminProductList', () => {
  const row = { ...draft, stock: 5 };

  it('lists products with price, stock and status', async () => {
    await open('/admin?page=1');
    await answer('GET', `${BASE}?page=1`, { items: [row], page: 1, pageSize: 1, totalItems: 3 });
    const cells = [...page().querySelectorAll('td')].map((cell) => cell.textContent.trim());
    expect(cells).toEqual(['Linen Shirt', 'Shirts', '₹1,499.50', '5', 'Draft']);
    expect(text()).toContain('Previous');
    expect(text()).toContain('Next');
  });

  it('says when there are none', async () => {
    await open('/admin');
    await answer('GET', `${BASE}?page=0`, { items: [], page: 0, pageSize: 50, totalItems: 0 });
    expect(text()).toContain('No products yet.');
    expect(text()).not.toContain('Next');
  });

  it('explains a failure', async () => {
    await open('/admin');
    await refuse(`${BASE}?page=0`, 500, null);
    expect(find('[role=alert]').textContent).toContain('Something went wrong');
  });
});

describe('AdminProductEdit', () => {
  it('creates a draft with the price in paise and opens it', async () => {
    await open('/admin/products/new');
    type('#name', 'Linen Shirt');
    type('#description', 'Cool in summer');
    type('#rupees', '1499.95');
    await submit('#details');
    expect(await answer('POST', BASE, draft)).toEqual({
      name: 'Linen Shirt',
      description: 'Cool in summer',
      category: 'SHIRTS',
      pricePaise: 149995,
    });
    expect(TestBed.inject(Router).url).toBe('/admin/products/p1');
  });

  it('does not send incomplete details', async () => {
    await open('/admin/products/new');
    await submit('#details');
    http.expectNone(BASE);
    expect(text()).toContain('Enter a name');
    expect(text()).toContain('Enter a description');
    expect(text()).toContain('Enter a price');
  });

  it('saves edits together with the version they were based on', async () => {
    await openDraft();
    expect(find<HTMLInputElement>('#rupees').value).toBe('1499.5');
    type('#name', 'New name');
    await submit('#details');
    expect(
      await answer('PUT', `${BASE}/p1`, { ...draft, name: 'New name', version: 4 }),
    ).toMatchObject({ version: 3, details: { name: 'New name', pricePaise: 149950 } });
    expect(text()).toContain('Saved.');
  });

  it('shows why the server refused a change', async () => {
    await openDraft();
    await click('Publish');
    await refuse(`${BASE}/p1/status`, 409, { detail: 'Add at least one size.' });
    expect(find('[role=alert]').textContent).toBe('Add at least one size.');
  });

  it('publishes and archives', async () => {
    await openDraft();
    await click('Publish');
    const active = { ...draft, status: 'ACTIVE' };
    expect(await answer('PUT', `${BASE}/p1/status`, active)).toEqual({ status: 'ACTIVE' });
    expect(text()).toContain('See it in the shop');
    await click('Archive');
    expect(await answer('PUT', `${BASE}/p1/status`, draft)).toEqual({ status: 'ARCHIVED' });
  });

  it('adds a size without losing unsaved details or the version they are based on', async () => {
    await openDraft();
    type('#name', 'Unsaved name');
    type('#size', 'L');
    type('#colour', 'नीला');
    type('#stock', '7');
    await submit('#variant');
    expect(await answer('POST', `${BASE}/p1/variants`, {})).toEqual({
      size: 'L',
      colour: 'नीला',
      stock: 7,
    });
    await answer('GET', `${BASE}/p1`, { ...draft, version: 9 });
    expect(find<HTMLInputElement>('#name').value).toBe('Unsaved name');
    expect(find<HTMLInputElement>('#size').value).toBe('');

    await submit('#details');
    expect(await answer('PUT', `${BASE}/p1`, draft)).toMatchObject({ version: 3 });
  });

  it('checks a new size before sending it', async () => {
    await openDraft();
    await submit('#variant');
    http.expectNone(`${BASE}/p1/variants`);
    expect(text()).toContain('Enter a size such as M or 32');
  });

  it('sends stock changes as a difference and ignores empty ones', async () => {
    await openDraft();
    await click('Apply');
    http.expectNone(`${BASE}/variants/v1/stock`);
    find<HTMLInputElement>('td input').value = '-2';
    await click('Apply');
    expect(await answer('POST', `${BASE}/variants/v1/stock`, {})).toEqual({ change: -2 });
    await answer('GET', `${BASE}/p1`, draft);
    expect(text()).toContain('Stock changed.');
  });

  it('uploads an image with its description', async () => {
    await openDraft();
    await submit('#image');
    expect(find('[role=alert]').textContent).toContain('Choose an image');

    const file = new File(['x'], 'shirt.png', { type: 'image/png' });
    Object.defineProperty(find('#file'), 'files', { value: [file] });
    await submit('#image');
    http.expectNone(`${BASE}/p1/images`);
    expect(text()).toContain('up to 200 characters');

    type('#altText', 'A blue shirt');
    await submit('#image');
    const sent = (await answer('POST', `${BASE}/p1/images`, {})) as FormData;
    expect(sent.get('altText')).toBe('A blue shirt');
    expect((sent.get('file') as File).name).toBe('shirt.png');
    await answer('GET', `${BASE}/p1`, draft);
    expect(text()).toContain('Image added.');
  });

  it('removes an image', async () => {
    await openDraft();
    await click('Remove');
    await answer('DELETE', `${BASE}/p1/images/i1`, null);
    await answer('GET', `${BASE}/p1`, { ...draft, images: [] });
    expect(page().querySelector('.images img')).toBeNull();
  });
});
