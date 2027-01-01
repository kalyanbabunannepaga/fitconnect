import { Injectable, signal } from '@angular/core';

/** Tells screens that classes were changed from this browser, so they need not wait for their next poll. */
@Injectable({ providedIn: 'root' })
export class Timetable {
  private readonly version = signal(0);
  /** Goes up with every change. */
  readonly changes = this.version.asReadonly();

  changed(): void {
    this.version.update(n => n + 1);
  }
}
