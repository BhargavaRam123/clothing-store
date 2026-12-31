import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth.service';

/** Sends visitors to the login page and brings them back afterwards. */
export const signedInGuard: CanActivateFn = (route, state) =>
  inject(AuthService).user() !== null ||
  inject(Router).createUrlTree(['/login'], { queryParams: { next: state.url } });
