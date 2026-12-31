import { Injectable, computed, effect, inject, signal, untracked } from '@angular/core';
import { Api } from './api';
import { Auth } from './auth';

/** The logged-in person's picture, shared by the top bar and the profile page. */
@Injectable({ providedIn: 'root' })
export class Avatar {
  private readonly api = inject(Api);
  private readonly auth = inject(Auth);
  private readonly email = computed(() => this.auth.session()?.email ?? null);
  private readonly current = signal<string | null>(null);
  readonly photo = this.current.asReadonly();

  constructor() {
    effect(() => {
      const email = this.email();
      untracked(() => {
        this.current.set(null);
        if (email) this.load(email);
      });
    });
  }

  /** Crops to a square and shrinks in the browser, so only a small file is sent. */
  async save(file: File): Promise<void> {
    const image = await createImageBitmap(file).catch(() => { throw new Error('That file is not a picture.'); });
    const side = Math.min(image.width, image.height);
    const canvas = Object.assign(document.createElement('canvas'), { width: 256, height: 256 });
    canvas.getContext('2d')!.drawImage(image, (image.width - side) / 2, (image.height - side) / 2, side, side, 0, 0, 256, 256);
    this.current.set((await this.api.setPhoto(canvas.toDataURL('image/jpeg', 0.85))).photo);
  }

  async remove(): Promise<void> {
    this.current.set((await this.api.setPhoto(null)).photo);
  }

  private async load(email: string): Promise<void> {
    try {
      const { photo } = await this.api.photo();
      if (email === this.email()) this.current.set(photo ?? null);
    } catch { /* the initial is shown instead */ }
  }
}
