import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { AuthService } from './auth.service';
import { sessionExpiredInterceptor } from './session-expired.interceptor';

describe('sessionExpiredInterceptor', () => {
  it.each([
    ['/api/v1/admin/products', 401, true],
    ['/api/v1/admin/products', 403, false],
    ['/api/v1/auth/login', 401, false],
  ])('%s with status %i: goes to login is %s', (url, status, expected) => {
    const navigateByUrl = vi.fn();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([sessionExpiredInterceptor])),
        provideHttpClientTesting(),
        { provide: Router, useValue: { navigateByUrl } },
      ],
    });
    const auth = TestBed.inject(AuthService);
    const http = TestBed.inject(HttpTestingController);
    auth.refresh().subscribe();
    http
      .expectOne('/api/v1/auth/session')
      .flush({ user: { fullName: 'A', email: 'a@example.com', role: 'ADMIN' } });

    TestBed.inject(HttpClient).get(url).subscribe({ error: vi.fn() });
    http.expectOne(url).flush(null, { status, statusText: 'x' });

    expect(auth.user() === null).toBe(expected);
    expect(navigateByUrl.mock.calls).toEqual(expected ? [['/login']] : []);
  });
});
