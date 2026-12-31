import { Injectable, inject } from '@angular/core';
import { Api } from './api';
import { Payments } from './payments';

/** Books a class and takes the payment. Used by the timetable and the plan page. */
@Injectable({ providedIn: 'root' })
export class Booker {
  private readonly api = inject(Api);
  private readonly payments = inject(Payments);
  /** One idempotency key per class, reused on retry so a slow network cannot book twice. */
  private readonly keys = new Map<number, string>();

  async book(slot: { id: number; title: string }): Promise<string> {
    const key = this.keys.get(slot.id) ?? crypto.randomUUID?.() ?? `${Date.now()}-${Math.random().toString(36).slice(2)}`;
    this.keys.set(slot.id, key);
    const booking = await this.api.book(key, slot.id);
    if (booking.status === 'PENDING') await this.payments.pay(booking);
    this.keys.delete(slot.id);
    return booking.status === 'CANCELLED' || booking.status === 'EXPIRED'
      ? 'That earlier attempt has ended. Tap Book again.'
      : `You're in: ${slot.title}. Check My bookings.`;
  }
}
