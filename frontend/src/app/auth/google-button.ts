import { Component, inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { AuthService } from './auth.service';

const NEXT_KEY = 'after-google';

/**
 * A normal link, not a router link: the browser leaves our site for Google and comes back to /login.
 * Shape, colours and wording follow Google's branding rules.
 */
@Component({
  selector: 'app-google-button',
  template: `
    @if (auth.googleLogin()) {
      <a class="google" href="/api/v1/auth/oauth/google" (click)="remember()">
        <svg viewBox="0 0 48 48" width="20" height="20" aria-hidden="true">
          <path
            fill="#EA4335"
            d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z"
          />
          <path
            fill="#4285F4"
            d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z"
          />
          <path
            fill="#FBBC05"
            d="M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z"
          />
          <path
            fill="#34A853"
            d="M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z"
          />
        </svg>
        Continue with Google
      </a>
      <p class="or"><span>or use your email</span></p>
    }
  `,
  styles: `
    .google {
      display: flex;
      gap: 0.625rem;
      align-items: center;
      justify-content: center;
      min-height: 2.75rem;
      padding: 0 0.75rem;
      color: #1f1f1f;
      background: #fff;
      border: 1px solid #747775;
      border-radius: var(--radius);
      font-weight: 600;
      text-decoration: none;
    }

    .google:hover {
      background: #f7f8fa;
    }

    .or {
      display: flex;
      gap: 0.75rem;
      align-items: center;
      margin: 1.25rem 0;
      color: var(--muted);
    }

    .or::before,
    .or::after {
      flex: 1;
      border-top: 1px solid var(--line);
      content: '';
    }
  `,
})
export class GoogleButton {
  protected readonly auth = inject(AuthService);
  private readonly next = inject(ActivatedRoute).snapshot.queryParamMap.get('next');

  /** The page is about to close, so keep where the visitor was going until they come back. */
  protected remember(): void {
    if (this.next) {
      sessionStorage.setItem(NEXT_KEY, this.next);
    } else {
      sessionStorage.removeItem(NEXT_KEY);
    }
  }
}

export function takeRememberedPage(): string | null {
  const next = sessionStorage.getItem(NEXT_KEY);
  sessionStorage.removeItem(NEXT_KEY);
  return next;
}

/** What the server says in /login?google=... when it did not work. */
export function googleErrorMessage(result: string | null): string {
  switch (result) {
    case null:
    case 'done':
    case 'cancelled':
      return '';
    case 'exists':
      return 'This email already has an account here. Please log in the way you did before.';
    case 'unverified':
      return "Google hasn't verified this email address, so we can't use it.";
    default:
      return "Logging in with Google didn't work. Please try again.";
  }
}
