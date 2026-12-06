import {
  Component,
  Input,
  AfterViewInit,
  OnDestroy,
  ViewChild,
  ElementRef,
  inject,
  effect,
} from '@angular/core';
import { ThemeService } from '../../core/services/theme.service';

/**
 * Uniwersalna owijka na widgety osadzane TradingView (ticker tape, heatmapa,
 * kalendarz ekonomiczny itd.). Wstrzykuje skrypt z konfiguracją JSON do
 * kontenera zgodnie ze standardową strukturą TradingView.
 *
 * Wymusza `colorTheme` zgodny z motywem aplikacji i przerysowuje widget przy
 * każdej zmianie motywu — dzięki temu pasek nie odstaje kolorami od reszty.
 */
@Component({
  selector: 'app-tv-widget',
  standalone: true,
  template: `
    <div class="tradingview-widget-container" #container [style.height]="height">
      <div class="tradingview-widget-container__widget" [style.height]="height"></div>
    </div>
  `,
  styles: [
    ':host{display:block;width:100%}.tradingview-widget-container{width:100%}',
  ],
})
export class TvWidgetComponent implements AfterViewInit, OnDestroy {
  /** URL skryptu widgetu, np. embed-widget-ticker-tape.js */
  @Input() scriptSrc!: string;
  /** Konfiguracja widgetu (obiekt serializowany do JSON) */
  @Input() config: Record<string, unknown> = {};
  /** Wysokość kontenera, np. "100%" lub "500px" */
  @Input() height = '100%';

  @ViewChild('container', { static: true }) container!: ElementRef<HTMLDivElement>;
  private script: HTMLScriptElement | null = null;
  private ready = false;
  private themeService = inject(ThemeService);

  constructor() {
    // Przerysuj widget, gdy zmieni się motyw (jasny/ciemny).
    effect(() => {
      this.themeService.theme();
      if (this.ready) this.render();
    });
  }

  ngAfterViewInit(): void {
    this.ready = true;
    this.render();
  }

  private render(): void {
    const widget = this.container.nativeElement.querySelector(
      '.tradingview-widget-container__widget'
    ) as HTMLElement | null;
    if (!widget) return;

    // wyczyść poprzedni render (iframe + skrypt)
    widget.innerHTML = '';
    this.script?.remove();

    // colorTheme zgodny z motywem aplikacji — nadpisuje to, co poda rodzic.
    // isTransparent:false → TradingView maluje własne, pełne tło w kolorze motywu
    // (ciemne w ciemnym, jasne w jasnym) — bez żadnego białego przebłysku.
    const cfg = {
      ...this.config,
      colorTheme: this.themeService.theme() === 'light' ? 'light' : 'dark',
      isTransparent: false,
    };

    const script = document.createElement('script');
    script.src = this.scriptSrc;
    script.async = true;
    script.type = 'text/javascript';
    script.innerHTML = JSON.stringify(cfg);
    widget.appendChild(script);
    this.script = script;
  }

  ngOnDestroy(): void {
    this.script?.remove();
  }
}
