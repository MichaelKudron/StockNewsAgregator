import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ArticleService } from '../../core/services/article.service';

@Component({
  selector: 'app-reprocess',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './reprocess.component.html',
  styleUrl: './reprocess.component.scss',
})
export class ReprocessComponent implements OnInit {
  private articleService = inject(ArticleService);

  running = signal(false);
  result = signal<string | null>(null);
  error = signal(false);
  pending = signal<number | null>(null);

  ngOnInit(): void {
    this.loadPending();
  }

  private loadPending(): void {
    this.articleService.getReprocessPending().subscribe({
      next: n => this.pending.set(n),
      error: () => this.pending.set(null),
    });
  }

  runBackfill(): void {
    this.running.set(true);
    this.result.set(null);
    this.error.set(false);
    // bezpieczny backfill — uzupełnia brakujące rationale na istniejących powiązaniach
    this.articleService.reprocess().subscribe({
      next: r => {
        this.running.set(false);
        if (r.status === 'nothing' || r.articles === 0) {
          this.result.set('Wszystkie powiązania mają już rationale — nic do uzupełnienia. 🎉');
          this.pending.set(0);
        } else {
          this.result.set(
            `Rozpoczęto. ${r.articles} artykułów bez pełnego uzasadnienia jest przetwarzanych w tle ` +
            `(ponowna analiza sentymentu modelem Bielik). Uzasadnienia będą pojawiać się na stronach ` +
            `spółek stopniowo (ok. 30–60 s na artykuł).`
          );
          // odśwież licznik po chwili (przebieg leci w tle)
          setTimeout(() => this.loadPending(), 3000);
        }
      },
      error: () => {
        this.running.set(false);
        this.error.set(true);
      },
    });
  }
}
