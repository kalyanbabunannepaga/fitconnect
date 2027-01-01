import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/** The names this app can draw. */
export type IconName = 'strength' | 'spin' | 'hiit' | 'yoga' | 'evening' | 'move' | 'run'
  | 'breakfast' | 'lunch' | 'snack' | 'dinner' | 'lock' | 'repeat' | 'card' | 'send' | 'bell';

/** One line icon in the surrounding text's colour. Decoration only, so always hidden from screen readers. */
@Component({
  selector: 'app-icon',
  templateUrl: './icon.html',
  host: { 'aria-hidden': 'true', style: 'display: inline-flex' },
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class Icon {
  readonly name = input.required<IconName>();
  readonly size = input(24);
}
