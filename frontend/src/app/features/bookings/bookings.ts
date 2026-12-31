import { RouterLink } from '@angular/router';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Api } from '../../core/api';
import { Confirm } from '../../core/confirm';
import { errorMessage } from '../../core/errors';
import { refreshLive } from '../../core/live';
import { MyBooking, Slot } from '../../core/models';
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
  protected readonly bookings = signal<MyBooking[]>([]);
  private readonly slots = signal<Slot[]>([]);
  protected readonly status = signal('');
  protected readonly confirmed = computed(() => this.bookings().filter(b => b.status === 'CONFIRMED'));
  protected readonly unpaid = computed(() => this.bookings().filter(b => b.status === 'PENDING').length);
  protected readonly nextClass = computed(() => this.confirmed()
    .filter(b => Date.parse(b.startsAt) > Date.now())
    .sort((a, b) => Date.parse(a.startsAt) - Date.parse(b.startsAt))[0]);

  constructor() {
    refreshLive(() => this.load());
  }

  protected options(booking: MyBooking): Slot[] {
    return this.slots().filter(s => s.title === booking.title && s.id !== booking.sessionId && s.booked < s.capacity);
  }

  protected pay(booking: MyBooking): Promise<void> {
    return this.act('Payment received.', () => this.payments.pay(booking));
  }

  protected async cancel(booking: MyBooking): Promise<void> {
    if (!await this.dialog.ask(`Cancel ${booking.title}?`, 'Your spot will be released.', 'Cancel booking')) return;
    await this.act('Booking cancelled.', () => this.api.cancel(booking.id));
  }

  protected move(booking: MyBooking, select: HTMLSelectElement): void {
    const target = Number(select.value);
    select.value = '';
    if (target) this.act('Booking moved.', () => this.api.move(booking.id, target));
  }

  private async act(done: string, work: () => Promise<unknown>): Promise<void> {
    try {
      await work();
      this.status.set(done);
    } catch (e) {
      this.status.set(errorMessage(e));
    }
    await this.load();
  }

  private async load(): Promise<void> {
    const [bookings, slots] = await Promise.all([this.api.mine(), this.api.slots()]);
    this.bookings.set(bookings);
    this.slots.set(slots);
  }
}
