import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { CartService } from '../cart/cart.service';
import { ProductList } from './product-list';
import { ProductPage } from './product-page';
import { Product, ProductCard } from './shop.service';

const shirt: ProductCard = {
  slug: 'linen-shirt-1',
  name: 'Linen Shirt',
  category: 'SHIRTS',
  pricePaise: 149900,
  imageUrl: '/api/v1/images/1',
  imageAlt: 'A folded shirt',
  inStock: true,
};
const hat: ProductCard = {
  ...shirt,
  slug: 'hat-2',
  name: 'Hat',
  imageUrl: null,
  imageAlt: null,
  inStock: false,
};

let http: HttpTestingController;
let harness: RouterTestingHarness;

async function open(url: string): Promise<void> {
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      provideRouter([
        { path: '', component: ProductList },
        { path: 'products/:slug', component: ProductPage },
      ]),
    ],
  });
  http = TestBed.inject(HttpTestingController);
  harness = await RouterTestingHarness.create(url);
}

const page = () => harness.routeNativeElement!.parentElement!;
const text = () => page().textContent.replace(/\s+/g, ' ');

describe('ProductList', () => {
  const answer = async (
    url: string,
    items: ProductCard[],
    totalItems = items.length,
    number = 0,
  ) => {
    http.expectOne(url).flush({ items, page: number, pageSize: 24, totalItems });
    await harness.fixture.whenStable();
  };
  const answerFilters = () =>
    http
      .expectOne('/api/v1/products/filters')
      .flush({ categories: ['SHIRTS', 'JACKETS'], sizes: ['L', 'M'], colours: ['Blue'] });

  it('shows products with prices and marks sold-out ones', async () => {
    await open('/');
    answerFilters();
    expect(text()).toContain('Loading clothes');
    await answer('/api/v1/products', [shirt, hat]);
    expect(text()).toContain('2 items');
    expect(page().querySelector('.products a')?.textContent).toMatch(/Linen Shirt\s*₹1,499\s*$/);
    expect(text().match(/Sold out/g)).toHaveLength(1);
    expect(page().querySelector('.products a')?.getAttribute('href')).toBe(
      '/products/linen-shirt-1',
    );
    expect(page().querySelectorAll('.products img')).toHaveLength(1);
  });

  it('puts the chosen filters in the address and starts again at page one', async () => {
    await open('/?page=1&size=M');
    answerFilters();
    await answer('/api/v1/products?size=M&page=1', [shirt], 30, 1);
    const size = page().querySelector<HTMLSelectElement>('[formControlName=size]')!;
    expect(size.value).toBe('M');

    const search = page().querySelector<HTMLInputElement>('[formControlName=q]')!;
    search.value = 'linen & cotton';
    search.dispatchEvent(new Event('input'));
    page().querySelector('form')!.dispatchEvent(new Event('submit'));
    await harness.fixture.whenStable();
    expect(TestBed.inject(Router).parseUrl(TestBed.inject(Router).url).queryParams).toEqual({
      q: 'linen & cotton',
      size: 'M',
    });
    await answer('/api/v1/products?q=linen%20%26%20cotton&size=M', []);
    expect(text()).toContain('No clothes match');
  });

  it.each([
    [0, ['Next']],
    [1, ['Previous', 'Next']],
    [2, ['Previous']],
  ])('on page %i of three, links to %o', async (number, links) => {
    await open(`/?page=${number}`);
    answerFilters();
    await answer(`/api/v1/products?page=${number}`, [shirt], 60, number);
    const shown = [...page().querySelectorAll('.pages a')].map((link) => link.textContent.trim());
    expect(shown).toEqual(links);
  });

  it('welcomes visitors on the front page only', async () => {
    await open('/');
    answerFilters();
    await answer('/api/v1/products', [shirt]);
    expect(text()).toContain('See the clothes');
    expect(text()).toContain('All clothes');
  });

  it('marks the chosen category and offers only categories with products', async () => {
    await open('/?category=JACKETS');
    answerFilters();
    await answer('/api/v1/products?category=JACKETS', [shirt]);
    const links = [...page().querySelectorAll('.categories a')];
    expect(links.map((link) => link.textContent)).toEqual(['All', 'Shirts', 'Jackets']);
    expect(page().querySelector('[aria-current]')?.textContent).toBe('Jackets');
    expect(page().querySelector('h2')?.textContent).toBe('Jackets');
    expect(text()).not.toContain('See the clothes');
  });

  it('applies a size as soon as it is chosen and keeps the category', async () => {
    await open('/?category=SHIRTS');
    answerFilters();
    await answer('/api/v1/products?category=SHIRTS', [shirt]);
    const size = page().querySelector<HTMLSelectElement>('[formControlName=size]')!;
    size.value = 'L';
    size.dispatchEvent(new Event('change'));
    await harness.fixture.whenStable();
    await answer('/api/v1/products?category=SHIRTS&size=L', [shirt]);
    expect(TestBed.inject(Router).url).toBe('/?category=SHIRTS&size=L');
  });

  it('explains when the shop cannot be reached', async () => {
    await open('/');
    http.expectOne('/api/v1/products/filters').error(new ProgressEvent('error'));
    http.expectOne('/api/v1/products').error(new ProgressEvent('error'));
    await harness.fixture.whenStable();
    expect(text()).toContain("couldn't load the clothes");
  });
});

describe('ProductPage', () => {
  const product: Product = {
    slug: 'linen-shirt-1',
    name: 'Linen Shirt',
    description: 'Cool in summer',
    category: 'SHIRTS',
    pricePaise: 149900,
    images: [{ url: '/api/v1/images/1', alt: 'A folded shirt' }],
    variants: [
      { id: '1', size: 'M', colour: 'Blue', inStock: true },
      { id: '2', size: 'L', colour: 'Blue', inStock: false },
      { id: '3', size: 'FREE', colour: 'White', inStock: true },
    ],
  };
  const sizes = () =>
    [...page().querySelectorAll('[aria-labelledby=size] button')].map((button) =>
      button.textContent.trim().replace(/\s+/g, ' '),
    );
  const click = async (label: string) => {
    [...page().querySelectorAll('button')].find((b) => b.textContent.trim() === label)!.click();
    await harness.fixture.whenStable();
  };
  const message = () => page().querySelector('[role=status]')!.textContent;

  it('shows the sizes of the chosen colour', async () => {
    await open('/products/linen-shirt-1');
    http.expectOne('/api/v1/products/linen-shirt-1').flush(product);
    await harness.fixture.whenStable();
    expect(text()).toContain('₹1,499');
    expect(sizes()).toEqual(['M', 'L (sold out)']);

    page().querySelectorAll<HTMLButtonElement>('.choices button')[1].click();
    await harness.fixture.whenStable();
    expect(sizes()).toEqual(['One size']);
  });

  it('adds the chosen size to the cart', async () => {
    localStorage.clear();
    await open('/products/linen-shirt-1');
    http.expectOne('/api/v1/products/linen-shirt-1').flush(product);
    await harness.fixture.whenStable();
    const cart = TestBed.inject(CartService);

    await click('Add to cart');
    expect(message()).toContain('Choose a size first.');
    await click('M');
    expect(message().trim()).toBe('');
    await click('Add to cart');
    expect(message()).toContain('Added to your cart.');
    expect(cart.items()).toEqual([{ variantId: '1', quantity: 1 }]);

    await click('White'); // Has only one size, so that is chosen already.
    await click('Add to cart');
    expect(cart.items()).toContainEqual({ variantId: '3', quantity: 1 });
    cart.setQuantity('3', 10);
    await click('Add to cart');
    expect(message()).toContain("can't hold any more");
  });

  it.each([
    [404, 'no longer available'],
    [500, "couldn't load"],
  ])('explains status %i', async (status, message) => {
    await open('/products/gone');
    http.expectOne('/api/v1/products/gone').flush(null, { status, statusText: 'x' });
    await harness.fixture.whenStable();
    expect(text()).toContain(message);
  });

  it('can open another product after one failed', async () => {
    await open('/products/gone');
    http.expectOne('/api/v1/products/gone').flush(null, { status: 404, statusText: 'x' });
    await harness.navigateByUrl('/products/linen-shirt-1');
    http.expectOne('/api/v1/products/linen-shirt-1').flush(product);
    await harness.fixture.whenStable();
    expect(text()).toContain('Cool in summer');
  });
});
