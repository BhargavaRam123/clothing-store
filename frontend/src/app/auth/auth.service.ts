import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { computed, inject, Injectable, signal } from '@angular/core';
import { map, Observable, switchMap, tap } from 'rxjs';

export interface User {
  fullName: string;
  email: string;
  role: 'CUSTOMER' | 'ADMIN';
}

export interface Registration {
  fullName: string;
  email: string;
  password: string;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly current = signal<User | null>(null);
  private readonly google = signal(false);

  readonly user = this.current.asReadonly();
  /** Whether the server offers signing in with Google. */
  readonly googleLogin = this.google.asReadonly();
  /** Only decides what to show. The server checks the role on every request. */
  readonly isAdmin = computed(() => this.current()?.role === 'ADMIN');

  refresh(): Observable<User | null> {
    return this.http.get<{ user: User | null; googleLogin: boolean }>('/api/v1/auth/session').pipe(
      tap(({ googleLogin }) => this.google.set(googleLogin)),
      map(({ user }) => user),
      tap((user) => this.current.set(user)),
    );
  }

  login(email: string, password: string): Observable<User | null> {
    const form = new HttpParams({ fromObject: { email, password } });
    return this.http.post('/api/v1/auth/login', form).pipe(switchMap(() => this.refresh()));
  }

  register(registration: Registration): Observable<User | null> {
    return this.http
      .post('/api/v1/auth/register', registration)
      .pipe(switchMap(() => this.login(registration.email, registration.password)));
  }

  /** The server has already ended the session. */
  forget(): void {
    this.current.set(null);
  }

  /** Refreshing afterwards also fetches a new CSRF cookie for the next login. */
  logout(): Observable<User | null> {
    return this.http.post('/api/v1/auth/logout', null).pipe(switchMap(() => this.refresh()));
  }
}

export function authErrorMessage(error: unknown): string {
  switch (error instanceof HttpErrorResponse ? error.status : 0) {
    case 400:
      return 'Please check the details you entered.';
    case 401:
      return 'Email or password is incorrect.';
    case 409:
      return 'An account with this email already exists. Try logging in, or continue with Google.';
    case 429:
      return 'Too many attempts. Please wait a few minutes and try again.';
    default:
      return 'Something went wrong. Please try again.';
  }
}
