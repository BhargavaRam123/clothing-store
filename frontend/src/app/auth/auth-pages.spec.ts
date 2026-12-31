import { HttpErrorResponse } from '@angular/common/http';
import { Component, signal, Type } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { of, Subject, throwError } from 'rxjs';
import { AuthService } from './auth.service';
import { Login } from './login';
import { Register } from './register';

@Component({ template: '' })
class Blank {}

const auth = {
  login: vi.fn(),
  register: vi.fn(),
  isAdmin: signal(false),
  user: signal<object | null>(null),
  googleLogin: signal(false),
};

function open<T>(page: Type<T>) {
  TestBed.configureTestingModule({
    providers: [
      provideRouter([{ path: '**', component: Blank }]),
      { provide: AuthService, useValue: auth },
    ],
  });
  const fixture = TestBed.createComponent(page);
  fixture.detectChanges();
  return fixture;
}

async function submit<T>(fixture: ComponentFixture<T>, values: Record<string, string>) {
  const page = fixture.nativeElement as HTMLElement;
  for (const [id, value] of Object.entries(values)) {
    const input = page.querySelector<HTMLInputElement>(`#${id}`)!;
    input.value = value;
    input.dispatchEvent(new Event('input'));
  }
  page.querySelector('form')!.dispatchEvent(new Event('submit'));
  await fixture.whenStable();
  return page;
}

const credentials = { email: 'asha@example.com', password: 'long-enough-password' };

beforeEach(() => {
  vi.resetAllMocks();
  auth.isAdmin.set(false);
  auth.user.set(null);
  auth.googleLogin.set(false);
  sessionStorage.clear();
});

const openedWith = (params: Record<string, string>) =>
  TestBed.overrideProvider(ActivatedRoute, {
    useValue: { snapshot: { queryParamMap: convertToParamMap(params) } },
  });

describe('Google', () => {
  const link = (fixture: ComponentFixture<unknown>) =>
    (fixture.nativeElement as HTMLElement).querySelector<HTMLAnchorElement>('a.google');

  it.each([Login, Register])('is offered on %o only when the server supports it', (page) => {
    const fixture = open<Login | Register>(page);
    expect(link(fixture)).toBeNull();
    auth.googleLogin.set(true);
    fixture.detectChanges();
    expect(link(fixture)?.textContent).toContain('Continue with Google');
    expect(link(fixture)?.getAttribute('href')).toBe('/api/v1/auth/oauth/google');
  });

  it.each([
    [{ next: '/checkout' }, false, '/checkout'],
    [{}, false, '/'],
    [{}, true, '/admin'],
  ])('leaving from %o as admin %s comes back to %s', (params, isAdmin, expected) => {
    sessionStorage.setItem('after-google', '/left-from-last-time');
    auth.googleLogin.set(true);
    openedWith(params as Record<string, string>);
    const button = link(open(Login))!;
    button.addEventListener('click', (event) => event.preventDefault());
    button.click();

    TestBed.resetTestingModule();
    openedWith({ google: 'done' });
    auth.user.set({});
    auth.isAdmin.set(isAdmin);
    const navigate = vi.spyOn(Router.prototype, 'navigateByUrl');
    open(Login);
    expect(navigate).toHaveBeenCalledWith(expected);
    expect(sessionStorage.length).toBe(0);
  });

  it.each([
    ['exists', 'already has an account'],
    ['unverified', "hasn't verified"],
    ['failed', 'try again'],
    ['cancelled', ''],
    ['done', ''], // The session did not survive, so the form simply stays.
  ])('explains the result %s', (google, message) => {
    openedWith({ google });
    const navigate = vi.spyOn(Router.prototype, 'navigateByUrl');
    const alert = (open(Login).nativeElement as HTMLElement).querySelector('[role=alert]')!;
    expect(alert.textContent).toContain(message);
    expect(alert.textContent === '').toBe(message === '');
    expect(navigate).not.toHaveBeenCalled();
  });
});

describe('Login', () => {
  it.each([
    [false, '/'],
    [true, '/admin'],
  ])('when admin is %s, goes to %s', async (isAdmin, url) => {
    auth.login.mockReturnValue(of(null));
    auth.isAdmin.set(isAdmin);
    const navigate = vi.spyOn(Router.prototype, 'navigateByUrl');
    await submit(open(Login), credentials);
    expect(auth.login).toHaveBeenCalledWith(credentials.email, credentials.password);
    expect(navigate).toHaveBeenCalledWith(url);
  });

  it('shows why a login failed and allows another try', async () => {
    auth.login.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 401 })));
    const page = await submit(open(Login), credentials);
    expect(page.querySelector('[role=alert]')?.textContent).toContain('incorrect');
    expect(page.querySelector('button')?.disabled).toBe(false);
  });

  it('does not send an incomplete form', async () => {
    const page = await submit(open(Login), {});
    expect(auth.login).not.toHaveBeenCalled();
    expect(page.textContent).toContain('Enter your email address.');
    expect(page.textContent).toContain('Enter your password.');
  });

  it('sends only one request when submitted twice', async () => {
    auth.login.mockReturnValue(new Subject());
    const fixture = open(Login);
    await submit(fixture, credentials);
    await submit(fixture, credentials);
    expect(auth.login).toHaveBeenCalledTimes(1);
  });
});

it.each([Login, Register])('%o returns to the page the visitor wanted', async (component) => {
  auth.login.mockReturnValue(of(null));
  auth.register.mockReturnValue(of(null));
  const route = { snapshot: { queryParamMap: convertToParamMap({ next: '/checkout' }) } };
  TestBed.overrideProvider(ActivatedRoute, { useValue: route });
  const navigate = vi.spyOn(Router.prototype, 'navigateByUrl');
  const fixture = open<Login | Register>(component);
  await submit(fixture, component === Login ? credentials : { fullName: 'Asha', ...credentials });
  expect(navigate).toHaveBeenCalledWith('/checkout');
});

describe('Register', () => {
  it('creates the account and goes to the shop', async () => {
    auth.register.mockReturnValue(of(null));
    const navigate = vi.spyOn(Router.prototype, 'navigateByUrl');
    await submit(open(Register), { fullName: 'Asha Rao', ...credentials });
    expect(auth.register).toHaveBeenCalledWith({ fullName: 'Asha Rao', ...credentials });
    expect(navigate).toHaveBeenCalledWith('/');
  });

  it('explains when the email is taken', async () => {
    auth.register.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 409 })));
    const page = await submit(open(Register), { fullName: 'Asha Rao', ...credentials });
    expect(page.querySelector('[role=alert]')?.textContent).toContain('already exists');
  });

  it('checks every field before sending', async () => {
    const page = await submit(open(Register), { email: 'nope', password: 'short' });
    expect(auth.register).not.toHaveBeenCalled();
    expect(page.textContent).toContain('Enter your name');
    expect(page.textContent).toContain('Enter a valid email address.');
    expect(page.textContent).toContain('must have 12 to 72 characters');
  });
});
