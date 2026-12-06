import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule, DatePipe } from '@angular/common';
import { ArticleService, PipelineStatus } from '../../core/services/article.service';

@Component({
  selector: 'app-pipeline',
  standalone: true,
  imports: [CommonModule, DatePipe],
  templateUrl: './pipeline.component.html',
  styleUrl: './pipeline.component.scss',
})
export class PipelineComponent implements OnInit {
  private articleService = inject(ArticleService);

  status = signal<PipelineStatus | null>(null);
  loading = signal(true);
  error = signal(false);

  /** Pokrycie uzasadnieniami (0–100%). */
  rationalePct = computed(() => {
    const s = this.status();
    if (!s || s.linksTotal === 0) return 0;
    return Math.round((s.linksWithRationale / s.linksTotal) * 100);
  });

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.error.set(false);
    this.articleService.getPipelineStatus().subscribe({
      next: s => { this.status.set(s); this.loading.set(false); },
      error: () => { this.error.set(true); this.loading.set(false); },
    });
  }
}
