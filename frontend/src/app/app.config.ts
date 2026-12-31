import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  ApplicationConfig,
  inject,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
} from '@angular/core';
import { provideRouter, withInMemoryScrolling } from '@angular/router';
import { catchError, of } from 'rxjs';
import { routes } from './app.routes';
import { AuthService } from './auth/auth.service';
import { sessionExpiredInterceptor } from './auth/session-expired.interceptor';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    // Angular copies the XSRF-TOKEN cookie into a header, which the API requires for changes.
    provideHttpClient(withInterceptors([sessionExpiredInterceptor])),
    provideRouter(
      routes,
      withInMemoryScrolling({ scrollPositionRestoration: 'enabled', anchorScrolling: 'enabled' }),
    ),
    // Find out who is signed in before the first page shows; if the API is down, carry on signed out.
    provideAppInitializer(() =>
      inject(AuthService)
        .refresh()
        .pipe(catchError(() => of(null))),
    ),
  ],
};
