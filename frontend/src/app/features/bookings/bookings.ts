import { RouterLink } from '@angular/router';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { Api } from '../../core/api';
import { Confirm } from '../../core/confirm';
import { errorMessage } from '../../core/errors';
import { refreshLive } from '../../core/live';
import { MyBooking, Place, Slot } from '../../core/models';
import { Payments } from '../../core/payments';
import { day, time } from '../../shared/format';
import { UpcomingClasses } from '../../shared/upcoming-classes/upcoming-classes';

@Component({
  selector: 'app-bookings',
  imports: [RouterLink, UpcomingClasses],
  templateUrl: './bookings.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class Bookings {
  private readonly api = inject(Api);
  private readonly payments = inject(Payments);
  private readonly dialog = inject(Confirm);
  protected readonly day = day;
  protected readonly time = time;
  /** Null until the first load, so an empty list is only shown when it really is empty. */
  protected readonly loaded = signal<MyBooking[] | null>(null);
  protected readonly bookings = computed(() => this.loaded() ?? []);
  protected readonly failed = signal(false);
  protected readonly busy = signal(false);
  private readonly slots = signal<Slot[]>([]);
  protected readonly status = signal('');
  protected readonly confirmed = computed(() => this.bookings().filter(b => b.status === 'CONFIRMED'));
  protected readonly unpaid = computed(() => this.bookings().filter(b => b.status === 'PENDING').length);
  protected readonly nextClass = computed(() => this.confirmed()
    .filter(b => Date.parse(b.startsAt) > Date.now())
    .sort((a, b) => Date.parse(a.startsAt) - Date.parse(b.startsAt))[0]);

  private readonly places = signal<Place[]>([]);
  protected readonly waiting = computed(() => this.places().flatMap(p => {
    const slot = this.slots().find(s => s.id === p.sessionId);
    return slot ? [{ slot, position: p.position }] : [];
  }));
  private readonly now = signal(Date.now());

  constructor() {
    const clock = setInterval(() => this.now.set(Date.now()), 1000);
    inject(DestroyRef).onDestroy(() => clearInterval(clock));
    refreshLive(() => this.load());
  }

  /** The stored state in the words a member reads. */
  protected statusName(status: string): string {
    const names: Record<string, string> = { PENDING: 'Payment due', CONFIRMED: 'Confirmed', CANCELLED: 'Cancelled', EXPIRED: 'Expired' };
    return names[status] ?? status;
  }

  /** Time left to pay for a held seat, as m:ss. */
  protected left(payBy: string): string {
    const seconds = Math.max(0, Math.floor((Date.parse(payBy) - this.now()) / 1000));
    return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`;
  }

  protected leave(slot: Slot): Promise<void> {
    return this.act('You left the waitlist.', () => this.api.leaveWaitlist(slot.id));
  }

  protected options(booking: MyBooking): Slot[] {
    return this.slots().filter(s => s.title === booking.title && s.id !== booking.sessionId && s.booked < s.capacity);
  }

  protected pay(booking: MyBooking): Promise<void> {
    return this.act('Payment received.', () => this.payments.pay(booking));
  }

  protected async cancel(booking: MyBooking): Promise<void> {
    if (this.busy() || !await this.dialog.ask(`Cancel ${booking.title}?`, 'Your spot will be released.', 'Cancel booking')) return;
    await this.act('Booking cancelled.', () => this.api.cancel(booking.id));
  }

  protected move(booking: MyBooking, select: HTMLSelectElement): void {
    const target = Number(select.value);
    select.value = '';
    if (target) this.act('Booking moved.', () => this.api.move(booking.id, target));
  }

  private async act(done: string, work: () => Promise<unknown>): Promise<void> {
    // A second tap while the first request runs would pay, cancel or move twice.
    if (this.busy()) return;
    this.busy.set(true);
    try {
      await work();
      this.status.set(done);
    } catch (e) {
      this.status.set(errorMessage(e));
    } finally {
      await this.load();
      this.busy.set(false);
    }
  }

  private async load(): Promise<void> {
    try {
      const [bookings, slots, places] = await Promise.all([this.api.mine(), this.api.slots(), this.api.waitlist()]);
      this.places.set(places);
      this.loaded.set(bookings);
      this.slots.set(slots);
      this.failed.set(false);
    } catch {
      this.failed.set(true);
    }
  }
}
