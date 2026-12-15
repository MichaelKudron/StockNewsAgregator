import { Component, OnInit, effect, inject, signal } from '@angular/core';
import { CommonModule, DatePipe } from '@angular/common';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { forkJoin, of } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { NotificationService } from '../../core/services/notification.service';
import { UserContentService } from '../../core/services/user-content.service';
import { ArticleService } from '../../core/services/article.service';
import { Article, ArticleSentiment } from '../../core/models/article.model';

type Tab = 'powiadomienia' | 'zapisane';

@Component({
  selector: 'app-my-news-page',
  standalone: true,
  imports: [CommonModule, DatePipe, RouterLink],
  templateUrl: './my-news-page.component.html',
  styleUrl: './my-news-page.component.scss',
})
export class MyNewsPageComponent implements OnInit {
  private notif = inject(NotificationService);
  private userContent = inject(UserContentService);
  private articleService = inject(ArticleService);
  private route = inject(ActivatedRoute);
  private router = inject(Router);

  readonly tab = signal<Tab>('powiadomienia');

  // ── Powiadomienia (z obserwowanych spółek) ──
  readonly notifications = this.notif.items;
  readonly notifLoading = this.notif.loading;

  // ── Zapisane ──
  readonly saved = signal<Article[]>([]);
  readonly savedLoading = signal(true);
  readonly savedError = signal(false);

  constructor() {
    // gdy zakładka „Z obserwowanych" jest aktywna i newsy się doczytają — oznacz jako przeczytane
    effect(() => {
      if (this.tab() === 'powiadomienia' && this.notifications().length) {
        this.notif.markAllSeen();
      }
    }, { allowSignalWrites: true });
  }

  ngOnInit(): void {
    const t = this.route.snapshot.queryParamMap.get('tab');
    this.setTab(t === 'zapisane' ? 'zapisane' : 'powiadomienia', false);
    this.notif.load();
    this.loadSaved();
  }

  setTab(t: Tab, updateUrl = true): void {
    this.tab.set(t);
    if (updateUrl) {
      this.router.navigate([], {
        relativeTo: this.route,
        queryParams: { tab: t },
        replaceUrl: true,
      });
    }
  }

  loadSaved(): void {
    this.savedLoading.set(true);
    this.savedError.set(false);
    this.userContent.listBookmarks().subscribe({
      next: ids => {
        if (!ids.length) { this.saved.set([]); this.savedLoading.set(false); return; }
        forkJoin(
          ids.map(id => this.articleService.getArticle(id).pipe(catchError(() => of(null))))
        ).subscribe({
          next: list => { this.saved.set(list.filter(a => a) as Article[]); this.savedLoading.set(false); },
          error: () => { this.savedError.set(true); this.savedLoading.set(false); },
        });
      },
      error: () => { this.savedError.set(true); this.savedLoading.set(false); },
    });
  }

  removeSaved(id: string): void {
    this.userContent.toggleBookmark(id).subscribe({
      next: () => this.saved.set(this.saved().filter(a => a.id !== id)),
      error: () => { /* ignore */ },
    });
  }

  reloadNotifications(): void {
    this.notif.load();
  }

  sentClass(s: ArticleSentiment): string {
    switch ((s ?? '').toLowerCase()) {
      case 'positive': return 'pos';
      case 'negative': return 'neg';
      case 'neutral':  return 'neu';
      case 'mixed':    return 'mix';
      default:         return 'none';
    }
  }
}
