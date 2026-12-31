import { HttpErrorResponse } from '@angular/common/http';

/** A sentence a member can understand, for any failure. */
export function errorMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.error?.detail) return error.error.detail;
    switch (error.status) {
      case 0: return 'Cannot reach the server.';
      case 400: return 'Please check what you entered.';
      case 429: return 'Too many requests. Wait a minute and try again.';
      default: return `Request failed (HTTP ${error.status}).`;
    }
  }
  return error instanceof Error ? error.message : 'Something went wrong.';
}
