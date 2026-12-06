import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule, DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { forkJoin, of } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { UserContentService } from '../../core/services/user-content.service';
import { ArticleService } from '../../core/services/article.service';
import { Article } from '../../core/models/article.model';

@Component({
  selector: 'app-bookmarks-page',
  standalone: true,
  imports: [CommonModule, DatePipe, RouterLink],
  templateUrl: './bookmarks-page.component.html',
  styleUrl: './bookmarks-page.component.scss',
})
export class BookmarksPageComponent implements OnInit {
  private userContent = inject(UserContentService);
  private articleService = inject(ArticleService);

  articles = signal<Article[]>([]);
  loading = signal(true);
  error = signal(false);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.error.set(false);
    this.userContent.listBookmarks().subscribe({
      next: ids => {
        if (!ids.length) { this.articles.set([]); this.loading.set(false); return; }
        forkJoin(
          ids.map(id => this.articleService.getArticle(id).pipe(catchError(() => of(null))))
        ).subscribe({
          next: list => {
            this.articles.set(list.filter(a => a) as Article[]);
            this.loading.set(false);
          },
          error: () => { this.error.set(true); this.loading.set(false); },
        });
      },
      error: () => { this.error.set(true); this.loading.set(false); },
    });
  }

  remove(id: string): void {
    this.userContent.toggleBookmark(id).subscribe({
      next: () => this.articles.set(this.articles().filter(a => a.id !== id)),
      error: () => { /* ignore */ },
    });
  }
}
