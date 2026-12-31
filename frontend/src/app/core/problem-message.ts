import { HttpErrorResponse } from '@angular/common/http';

/** The API writes `detail` for people to read, but only on errors they can do something about. */
export function problemMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 413) {
      return 'This file is too large. The limit is 10 MB.';
    }
    const detail = (error.error as { detail?: unknown } | null)?.detail;
    if ([400, 404, 409, 503].includes(error.status) && typeof detail === 'string') {
      return detail;
    }
  }
  return 'Something went wrong. Please try again.';
}
