import { Directive, ElementRef, afterRenderEffect, inject, input } from '@angular/core';

/**
 * Scrolls a chat to its end when the given value changes. Pass what marks a new line (such as the last message id),
 * so reloading the same messages does not pull someone back down while they read older ones.
 */
@Directive({ selector: '[appNewestInView]' })
export class NewestInView {
  readonly appNewestInView = input.required<unknown>();

  constructor() {
    const box: HTMLElement = inject(ElementRef).nativeElement;
    afterRenderEffect(() => {
      this.appNewestInView();
      box.scrollTop = box.scrollHeight;
    });
  }
}
