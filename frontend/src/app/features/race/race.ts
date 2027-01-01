import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Api } from '../../core/api';
import { errorMessage } from '../../core/errors';
import { RaceResult } from '../../core/models';
import { Trace } from './trace/trace';

@Component({
  selector: 'app-race',
  imports: [Trace],
  templateUrl: './race.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class Race {
  private readonly api = inject(Api);
  protected readonly dots = Array.from({ length: 200 }, (_, i) => i);
  protected readonly result = signal<RaceResult | null>(null);
  protected readonly running = signal(false);
  protected readonly error = signal('');
  private readonly shown = signal(0);
  protected readonly confirmed = computed(() => Math.min(this.shown(), this.result()?.confirmed ?? 0));
  protected readonly rejected = computed(() => Math.max(0, this.shown() - (this.result()?.confirmed ?? 0)));

  protected async run(): Promise<void> {
    this.running.set(true);
    this.error.set('');
    this.result.set(null);
    this.shown.set(0);
    try {
      this.result.set(await this.api.race());
      this.animate();
    } catch (e) {
      this.error.set(errorMessage(e));
    } finally {
      this.running.set(false);
    }
  }

  private animate(): void {
    const total = this.result()!.people;
    if (matchMedia('(prefers-reduced-motion: reduce)').matches) { this.shown.set(total); return; }
    const start = performance.now();
    const step = (now: number) => {
      const progress = Math.min(1, (now - start) / 1400);
      this.shown.set(Math.round(progress * total));
      if (progress < 1) requestAnimationFrame(step);
    };
    requestAnimationFrame(step);
  }
}
