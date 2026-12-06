import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ArticleService, Stats } from '../../core/services/article.service';

@Component({
  selector: 'app-stats',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './stats.component.html',
  styleUrl: './stats.component.scss',
})
export class StatsComponent implements OnInit {
  private articleService = inject(ArticleService);

  stats = signal<Stats | null>(null);
  loading = signal(true);
  error = signal(false);

  /** Maksimum dla skali wykresu słupkowego (artykuły/dzień). */
  maxPerDay = computed(() => {
    const s = this.stats();
    if (!s || !s.articlesPerDay.length) return 1;
    return Math.max(...s.articlesPerDay.map(d => d.count), 1);
  });

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.error.set(false);
    this.articleService.getStats().subscribe({
      next: s => {
        this.stats.set(s);
        this.loading.set(false);
      },
      error: () => {
        this.error.set(true);
        this.loading.set(false);
      },
    });
  }

  /** Suma ocenionych powiązań w rozkładzie (do procentów paska). */
  total(b: { positive: number; negative: number; neutral: number; mixed: number }): number {
    return b.positive + b.negative + b.neutral + b.mixed;
  }

  /** Krótka etykieta dnia „13.11". */
  dayLabel(iso: string): string {
    const d = new Date(iso);
    return `${d.getDate()}.${d.getMonth() + 1}`;
  }

  barHeight(count: number): number {
    return Math.max(4, Math.round((count / this.maxPerDay()) * 100));
  }
}
