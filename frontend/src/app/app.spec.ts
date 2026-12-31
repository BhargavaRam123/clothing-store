import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { computed, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { of } from 'rxjs';
import { App } from './app';
import { routes } from './app.routes';
import { AuthService, User } from './auth/auth.service';

const customer: User = { fullName: 'Asha Rao', email: 'asha@example.com', role: 'CUSTOMER' };
const admin: User = { ...customer, role: 'ADMIN' };

describe('App', () => {
  const user = signal<User | null>(null);
  const logout = vi.fn(() => of(null));

  beforeEach(() => {
    user.set(null);
    logout.mockClear();
    const auth = {
      user,
      googleLogin: signal(false),
      isAdmin: computed(() => user()?.role === 'ADMIN'),
      logout,
    };
    TestBed.configureTestingModule({
      providers: [
        provideRouter(routes),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: auth },
      ],
    });
  });

  async function header(signedIn: User | null): Promise<HTMLElement> {
    user.set(signedIn);
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    return (fixture.nativeElement as HTMLElement).querySelector('header')!;
  }

  it('offers login and signup to visitors', async () => {
    const text = (await header(null)).textContent;
    expect(text).toContain('Log in');
    expect(text).toContain('Create account');
    expect(text).not.toContain('Admin');
  });

  it('greets a customer without showing the admin link', async () => {
    const text = (await header(customer)).textContent;
    expect(text).toContain('Hi, Asha Rao');
    expect(text).not.toContain('Admin');
  });

  it('shows the admin link to admins', async () => {
    expect((await header(admin)).textContent).toContain('Admin');
  });

  it('logs out', async () => {
    (await header(customer)).querySelector('button')!.click();
    expect(logout).toHaveBeenCalledOnce();
  });

  it.each([
    ['/', null, '/'],
    ['/no-such-page', null, '/'],
    ['/login', null, '/login'],
    ['/register', null, '/register'],
    ['/admin', null, '/login'],
    ['/admin', customer, '/'],
    ['/admin', admin, '/admin'],
    ['/products/linen-shirt-1', null, '/products/linen-shirt-1'],
    ['/admin/products/new', customer, '/'],
    ['/admin/products/new', admin, '/admin/products/new'],
    ['/admin/orders', customer, '/'],
    ['/admin/orders', admin, '/admin/orders'],
    ['/cart', null, '/cart'],
    ['/checkout', null, '/login?next=%2Fcheckout'],
    ['/orders', customer, '/orders'],
    ['/orders/CS-7K3M9QXB', null, '/login?next=%2Forders%2FCS-7K3M9QXB'],
  ])('opening %s as %o ends at %s', async (url, signedIn, expected) => {
    user.set(signedIn);
    await RouterTestingHarness.create(url);
    expect(TestBed.inject(Router).url).toBe(expected);
  });
});
