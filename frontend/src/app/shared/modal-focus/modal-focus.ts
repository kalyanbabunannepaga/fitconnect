import { DestroyRef, Directive, ElementRef, afterRenderEffect, inject, input } from '@angular/core';

const FOCUSABLE = 'button:not([disabled]), a[href], input, select, textarea';

/**
 * Keeps the keyboard inside an open window: focuses it so Escape works at once, keeps Tab within it, and hands
 * focus back when it closes. Change the value when the window's content changes.
 */
@Directive({ selector: '[appModalFocus]', host: { tabindex: '-1', '(keydown.tab)': 'wrap($event)', '(keydown.shift.tab)': 'wrap($event)' } })
export class ModalFocus {
  readonly appModalFocus = input<unknown>('');
  private readonly box: HTMLElement = inject(ElementRef).nativeElement;

  constructor() {
    const before = document.activeElement as HTMLElement | null;
    inject(DestroyRef).onDestroy(() => before?.focus());
    afterRenderEffect(() => {
      this.appModalFocus();
      // The window itself, not a button, so that a stray Enter never confirms anything.
      if (!this.box.contains(document.activeElement)) this.box.focus();
    });
  }

  protected wrap(event: Event): void {
    const items = [...this.box.querySelectorAll<HTMLElement>(FOCUSABLE)];
    if (!items.length) return;
    const back = (event as KeyboardEvent).shiftKey;
    const edge = back ? items[0] : items[items.length - 1];
    if (document.activeElement === edge || document.activeElement === this.box) {
      event.preventDefault();
      (back ? items[items.length - 1] : items[0]).focus();
    }
  }
}
