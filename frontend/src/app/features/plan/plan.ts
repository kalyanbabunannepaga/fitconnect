import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Api } from '../../core/api';
import { AssistantIcon } from '../../shared/assistant-icon/assistant-icon';
import { Booker } from '../../core/booker';
import { Icon, IconName } from '../../shared/icon/icon';
import { errorMessage } from '../../core/errors';
import { Plan, Slot } from '../../core/models';
import { day, time } from '../../shared/format';

@Component({
  selector: 'app-plan',
  imports: [AssistantIcon, Icon, RouterLink],
  templateUrl: './plan.html',
  styleUrl: './plan.css',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class PlanPage {
  private readonly api = inject(Api);
  private readonly booker = inject(Booker);
  protected readonly day = day;
  protected readonly time = time;
  protected readonly goals = [
    { value: 'GENERAL', label: 'Stay fit' }, { value: 'STRENGTH', label: 'Build strength' },
    { value: 'FAT_LOSS', label: 'Burn fat' }, { value: 'FLEXIBILITY', label: 'Get flexible' }
  ];
  protected readonly member = signal<boolean | null>(null);
  protected readonly plan = signal<Plan | null>(null);
  protected readonly booked = signal(new Set<number>());
  protected readonly busy = signal(false);
  protected readonly status = signal('');
  protected readonly planning = signal(false);
  protected readonly workouts: IconName[] = ['strength', 'yoga', 'spin', 'hiit', 'move', 'run'];
  protected readonly steps = ['Reading this week’s classes', 'Matching workouts to your goal', 'Spacing out hard days', 'Putting your menu together'];
  protected readonly step = signal(0);
  /** Which day of the menu is open. */
  protected readonly menuDay = signal(0);
  protected readonly meals: Record<string, { label: string; icon: IconName }> = {
    BREAKFAST: { label: 'Breakfast', icon: 'breakfast' }, LUNCH: { label: 'Lunch', icon: 'lunch' },
    SNACK: { label: 'Snack', icon: 'snack' }, DINNER: { label: 'Dinner', icon: 'dinner' }
  };

  constructor() {
    this.api.membership().then(m => this.member.set(m.active)).catch(e => this.status.set(errorMessage(e)));
  }

  protected readonly conditions = [
    { value: 'DIABETES', label: 'Diabetes' }, { value: 'HIGH_BP', label: 'High BP' }, { value: 'HEART', label: 'Heart condition' },
    { value: 'ASTHMA', label: 'Asthma' }, { value: 'KNEE_PAIN', label: 'Knee pain' }, { value: 'BACK_PAIN', label: 'Back pain' },
    { value: 'THYROID', label: 'Thyroid' }
  ];
  protected readonly chosen = signal(new Set<string>());
  protected readonly none = signal(false);

  protected toggle(condition: string, on: boolean): void {
    this.chosen.update(set => {
      const next = new Set(set);
      if (on) next.add(condition);
      else next.delete(condition);
      return next;
    });
    if (on) this.none.set(false);
  }

  protected noConditions(on: boolean): void {
    this.none.set(on);
    if (on) this.chosen.set(new Set());
  }

  protected async suggest(goal: string, when: string, days: string, food: string, height: string, weight: string): Promise<void> {
    const heightCm = Math.round(Number(height));
    const weightKg = Math.round(Number(weight));
    if (!food || !(heightCm >= 120 && heightCm <= 230) || !(weightKg >= 30 && weightKg <= 250)) {
      this.status.set('Choose your food, and enter a height of 120 to 230 cm and a weight of 30 to 250 kg.');
      return;
    }
    if (!this.none() && !this.chosen().size) {
      this.status.set('Tick your health conditions, or "None of these".');
      return;
    }
    this.planning.set(true);
    this.step.set(0);
    const ticker = setInterval(() => this.step.update(n => Math.min(n + 1, this.steps.length - 1)), 600);
    // Long enough to follow the steps, even when the answer is quicker.
    const shown = new Promise(done => setTimeout(done, 2400));
    await this.run(async () => {
      this.plan.set(null);
      this.booked.set(new Set());
      const [plan] = await Promise.all([this.api.plan({
        goal, time: when, days: Number(days), food, heightCm, weightKg, conditions: [...this.chosen()]
      }), shown]);
      this.menuDay.set(0);
      this.plan.set(plan);
    });
    clearInterval(ticker);
    this.planning.set(false);
  }

  protected async book(slot: Slot): Promise<void> {
    await this.run(async () => {
      this.status.set(await this.booker.book(slot));
      this.booked.update(ids => new Set(ids).add(slot.id));
    });
  }

  private async run(action: () => Promise<void>): Promise<void> {
    this.busy.set(true);
    this.status.set('');
    try {
      await action();
    } catch (e) {
      this.status.set(errorMessage(e));
    } finally {
      this.busy.set(false);
    }
  }
}
