import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { Api } from '../../../core/api';
import { errorMessage } from '../../../core/errors';
import { TraceStep } from '../../../core/models';
import { Icon, IconName } from '../../../shared/icon/icon';

/** The stops a booking makes, in the order the server reports them. */
const STAGES: { icon: IconName; title: string; tool: string; why: string; showDetail: boolean }[] = [
  { icon: 'lock', title: 'Seat locked', tool: 'PostgreSQL', why: 'One conditional update, so a seat is never sold twice.', showDetail: false },
  { icon: 'repeat', title: 'Asked twice', tool: 'Idempotency key', why: 'The repeat gets the first booking back, not a second one.', showDetail: false },
  { icon: 'card', title: 'Paid and saved', tool: 'Transaction', why: 'Booking, payment and event are saved together or not at all.', showDetail: false },
  { icon: 'send', title: 'Event sent', tool: 'Outbox + Kafka', why: 'A relay reads the saved event, so none is lost.', showDetail: false },
  { icon: 'bell', title: 'Member told', tool: 'Consumer', why: 'The notification is stored once, even if sent twice.', showDetail: true }
];

/** Follows one real booking through the system, stop by stop. */
@Component({
  selector: 'app-trace',
  imports: [Icon],
  templateUrl: './trace.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class Trace {
  private readonly api = inject(Api);
  protected readonly steps = signal<TraceStep[]>([]);
  private readonly count = signal(0);
  /** Every stop, with its measured step once it has lit up. */
  protected readonly stages = computed(() => STAGES.map((stage, i) => ({ ...stage, step: i < this.count() ? this.steps()[i] : undefined })));
  protected readonly running = signal(false);
  protected readonly error = signal('');
  private timer = 0;

  constructor() {
    inject(DestroyRef).onDestroy(() => clearInterval(this.timer));
  }

  protected async run(): Promise<void> {
    this.running.set(true);
    this.error.set('');
    this.steps.set([]);
    this.count.set(0);
    clearInterval(this.timer);
    try {
      this.steps.set(await this.api.trace());
      this.count.set(1);
      // The server answers all at once; the stops appear one by one so they can be read.
      this.timer = window.setInterval(() => {
        this.count.update(n => n + 1);
        if (this.count() >= this.steps().length) clearInterval(this.timer);
      }, 600);
    } catch (e) {
      this.error.set(errorMessage(e));
    } finally {
      this.running.set(false);
    }
  }
}
