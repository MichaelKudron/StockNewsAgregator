import { Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { CommonModule, Location, DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { switchMap, catchError, EMPTY } from 'rxjs';
import { ArticleService } from '../../core/services/article.service';
import { Article, LinkedCompany } from '../../core/models/article.model';
import { AuthService } from '../../core/services/auth.service';
import { UserContentService, Comment } from '../../core/services/user-content.service';

@Component({
  selector: 'app-article-view',
  standalone: true,
  imports: [CommonModule, DatePipe, FormsModule, RouterLink],
  templateUrl: './article-view.component.html',
  styleUrl: './article-view.component.scss',
})
export class ArticleViewComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private location = inject(Location);
  private articleService = inject(ArticleService);
  private auth = inject(AuthService);
  private userContent = inject(UserContentService);

  isAdmin = this.auth.isAdmin;
  bookmarks = this.userContent.bookmarks;

  article = signal<Article | null>(null);
  companies = signal<LinkedCompany[]>([]);
  loading = signal(true);
  error = signal<string | null>(null);
  deleting = signal(false);
  bookmarkBusy = signal(false);

  // komentarze
  comments = signal<Comment[]>([]);
  newComment = signal('');
  commentBusy = signal(false);

  ngOnInit(): void {
    this.userContent.loadBookmarks();
    this.route.params
      .pipe(
        switchMap(params => {
          this.loading.set(true);
          this.error.set(null);
          this.article.set(null);
          this.companies.set([]);
          this.loadCompanies(params['id']);
          this.loadComments(params['id']);
          return this.articleService.getArticle(params['id']).pipe(
            catchError(() => {
              this.error.set('Nie udało się załadować artykułu.');
              this.loading.set(false);
              return EMPTY;
            })
          );
        })
      )
      .subscribe(article => {
        this.article.set(article);
        this.loading.set(false);
      });
  }

  private loadCompanies(id: string): void {
    this.articleService.getArticleCompanies(id).subscribe({
      next: c => this.companies.set(c),
      error: () => this.companies.set([]),
    });
  }

  private loadComments(id: string): void {
    this.userContent.getComments(id).subscribe({
      next: c => this.comments.set(c),
      error: () => this.comments.set([]),
    });
  }

  isBookmarked(): boolean {
    const a = this.article();
    return a ? this.userContent.isBookmarked(a.id) : false;
  }

  toggleBookmark(): void {
    const a = this.article();
    if (!a || this.bookmarkBusy()) return;
    this.bookmarkBusy.set(true);
    this.userContent.toggleBookmark(a.id).subscribe({
      next: () => this.bookmarkBusy.set(false),
      error: () => this.bookmarkBusy.set(false),
    });
  }

  addComment(): void {
    const a = this.article();
    const text = this.newComment().trim();
    if (!a || !text || this.commentBusy()) return;
    this.commentBusy.set(true);
    this.userContent.addComment(a.id, text).subscribe({
      next: c => {
        this.comments.set([c, ...this.comments()]);
        this.newComment.set('');
        this.commentBusy.set(false);
      },
      error: () => this.commentBusy.set(false),
    });
  }

  deleteComment(id: string): void {
    this.userContent.deleteComment(id).subscribe({
      next: () => this.comments.set(this.comments().filter(c => c.id !== id)),
      error: () => { /* ignore */ },
    });
  }

  /** Treść bywa niepełna w starszych rekordach — wtedy pokazujemy streszczenie */
  get bodyParagraphs(): string[] {
    const a = this.article();
    if (!a) return [];
    const content = a.content?.trim() ?? '';
    const text = content.length > 100 ? content : (a.summary ?? '');
    return text
      .split(/\n+/)
      .map(p => p.trim())
      .filter(p => p.length > 0);
  }

  get isSummaryOnly(): boolean {
    const a = this.article();
    if (!a) return false;
    return (a.content?.trim().length ?? 0) <= 100;
  }

  get publishedFormatted(): string {
    const d = this.article()?.publishedAt;
    if (!d) return '—';
    return new Date(d).toLocaleString('pl-PL', {
      year: 'numeric',
      month: 'long',
      day: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
    });
  }

  goBack(): void {
    this.location.back();
  }

  deleteArticle(): void {
    const a = this.article();
    if (!a || this.deleting()) return;
    const confirmed = confirm(
      `Usunąć artykuł „${a.title}"? Tej operacji nie można cofnąć — ` +
      `powiązania ze spółkami też zostaną skasowane.`
    );
    if (!confirmed) return;

    this.deleting.set(true);
    this.articleService.deleteArticle(a.id).subscribe({
      next: () => this.router.navigateByUrl('/news'),
      error: () => {
        this.deleting.set(false);
        this.error.set('Nie udało się usunąć artykułu.');
      },
    });
  }
}
