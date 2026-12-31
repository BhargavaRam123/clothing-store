import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService, authErrorMessage } from './auth.service';
import { GoogleButton } from './google-button';

@Component({
  selector: 'app-register',
  imports: [GoogleButton, ReactiveFormsModule, RouterLink],
  templateUrl: './register.html',
})
export class Register {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  private readonly next = inject(ActivatedRoute).snapshot.queryParamMap.get('next');

  protected readonly error = signal('');
  protected readonly busy = signal(false);
  // Keep these limits in step with RegisterRequest.java.
  protected readonly form = inject(NonNullableFormBuilder).group({
    fullName: ['', [Validators.required, Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(254)]],
    password: ['', [Validators.required, Validators.minLength(12), Validators.maxLength(72)]],
  });

  protected submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set('');
    this.auth.register(this.form.getRawValue()).subscribe({
      next: () => void this.router.navigateByUrl(this.next ?? '/'),
      error: (error: unknown) => {
        this.error.set(authErrorMessage(error));
        this.busy.set(false);
      },
    });
  }
}
