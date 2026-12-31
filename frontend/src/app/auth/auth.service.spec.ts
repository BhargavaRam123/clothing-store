import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AuthService, authErrorMessage, User } from './auth.service';

const asha: User = { fullName: 'Asha Rao', email: 'asha@example.com', role: 'CUSTOMER' };

describe('AuthService', () => {
  let http: HttpTestingController;
  let auth: AuthService;

  const answerSession = (user: User | null) =>
    http
      .expectOne({ method: 'GET', url: '/api/v1/auth/session' })
      .flush({ user, googleLogin: true });

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    auth = TestBed.inject(AuthService);
  });

  afterEach(() => http.verify());

  it('starts signed out', () => {
    expect(auth.user()).toBeNull();
    expect(auth.isAdmin()).toBe(false);
  });

  it('sends the login as a form without damaging special characters', () => {
    const password = 'a+b&c=d%20;é';
    auth.login('asha+shop@example.com', password).subscribe();
    const login = http.expectOne({ method: 'POST', url: '/api/v1/auth/login' }).request;
    const sent = new URLSearchParams(login.serializeBody() as string);
    expect(login.detectContentTypeHeader()).toContain('application/x-www-form-urlencoded');
    expect(sent.get('email')).toBe('asha+shop@example.com');
    expect(sent.get('password')).toBe(password);
  });

  it('knows the user after login and forgets them after logout', () => {
    auth.login(asha.email, 'secret').subscribe();
    http.expectOne('/api/v1/auth/login').flush(null);
    answerSession(asha);
    expect(auth.user()).toEqual(asha);
    expect(auth.googleLogin()).toBe(true);
    expect(auth.isAdmin()).toBe(false);

    auth.logout().subscribe();
    http.expectOne({ method: 'POST', url: '/api/v1/auth/logout' }).flush(null);
    answerSession(null);
    expect(auth.user()).toBeNull();
  });

  it('logs in straight after signing up', () => {
    const registration = { fullName: asha.fullName, email: asha.email, password: 'long-password' };
    auth.register(registration).subscribe();
    const request = http.expectOne('/api/v1/auth/register');
    expect(request.request.body).toEqual(registration);
    request.flush(null);
    http.expectOne('/api/v1/auth/login').flush(null);
    answerSession(asha);
    expect(auth.user()).toEqual(asha);
  });

  it('recognises an admin', () => {
    auth.refresh().subscribe();
    answerSession({ ...asha, role: 'ADMIN' });
    expect(auth.isAdmin()).toBe(true);
  });

  it.each([
    [400, 'check the details'],
    [401, 'incorrect'],
    [409, 'already exists'],
    [429, 'Too many attempts'],
    [500, 'Something went wrong'],
  ])('explains status %i', (status, text) => {
    expect(authErrorMessage(new HttpErrorResponse({ status }))).toContain(text);
  });

  it('has a message for errors that are not HTTP errors', () => {
    expect(authErrorMessage(new Error('boom'))).toContain('Something went wrong');
  });
});
