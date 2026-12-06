import { Injectable, effect, signal } from '@angular/core';

export type Theme = 'dark' | 'light';
const THEME_KEY = 'signalhub_theme';

/**
 * Motyw jasny/ciemny. Wybór zapamiętany w localStorage (per przeglądarka),
 * dostępny też dla niezalogowanych. Domyślnie ciemny.
 */
@Injectable({ providedIn: 'root' })
export class ThemeService {
  readonly theme = signal<Theme>(this.load());

  constructor() {
    // Przy każdej zmianie: ustaw atrybut na <html> i zapisz wybór.
    effect(() => {
      const t = this.theme();
      document.documentElement.setAttribute('data-theme', t);
      localStorage.setItem(THEME_KEY, t);
    });
  }

  toggle(): void {
    this.theme.set(this.theme() === 'dark' ? 'light' : 'dark');
  }

  private load(): Theme {
    const saved = localStorage.getItem(THEME_KEY);
    return saved === 'light' ? 'light' : 'dark';
  }
}
