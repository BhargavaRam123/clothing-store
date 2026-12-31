import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService, authErrorMessage } from './auth.service';
import { GoogleButton, googleErrorMessage, takeRememberedPage } from './google-button';

@Component({
  selector: 'app-login',
  imports: [GoogleButton, ReactiveFormsModule, RouterLink],
  templateUrl: './login.html',
})
export class Login {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly params = inject(ActivatedRoute).snapshot.queryParamMap;
  private readonly google = this.params.get('google');

  protected readonly error = signal(googleErrorMessage(this.google));
  protected readonly busy = signal(false);
  protected readonly form = inject(NonNullableFormBuilder).group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', Validators.required],
  });

  constructor() {
    // Back from Google: the session is already there, so go on to where the visitor wanted to be.
    if (this.google === 'done' && this.auth.user()) {
      this.goOn(takeRememberedPage());
    }
  }

  protected submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.busy()) {
      return;
    }
    const { email, password } = this.form.getRawValue();
    this.busy.set(true);
    this.error.set('');
    this.auth.login(email, password).subscribe({
      next: () => this.goOn(this.params.get('next')),
      error: (error: unknown) => {
        this.error.set(authErrorMessage(error));
        this.busy.set(false);
      },
    });
  }

  /** The router only opens our own pages, never another site. */
  private goOn(next: string | null): void {
    void this.router.navigateByUrl(next ?? (this.auth.isAdmin() ? '/admin' : '/'));
  }
}
