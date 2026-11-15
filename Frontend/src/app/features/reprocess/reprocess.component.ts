import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ArticleService } from '../../core/services/article.service';

@Component({
  selector: 'app-reprocess',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './reprocess.component.html',
  styleUrl: './reprocess.component.scss',
})
export class ReprocessComponent {
  private articleService = inject(ArticleService);

  running = signal(false);
  result = signal<string | null>(null);
  error = signal(false);

  jazda(): void {
    this.running.set(true);
    this.result.set(null);
    this.error.set(false);
    // bezpieczny backfill — uzupełnia brakujące rationale na istniejących powiązaniach
    this.articleService.reprocess().subscribe({
      next: r => {
        this.running.set(false);
        if (r.status === 'nothing' || r.articles === 0) {
          this.result.set('Wszystkie powiązania mają już rationale — nic do uzupełnienia. 🎉');
        } else {
          this.result.set(
            `Ruszyło! ${r.articles} artykułów bez pełnego rationale leci w tle: re-analiza sentymentu ` +
            `Bielikiem. Uzasadnienia będą narastać na stronach spółek (Bielik ~30-60 s/artykuł).`
          );
        }
      },
      error: () => {
        this.running.set(false);
        this.error.set(true);
      },
    });
  }
}
