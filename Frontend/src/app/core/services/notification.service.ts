import { Injectable, computed, inject, signal } from '@angular/core';
import { forkJoin, of } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { ArticleService } from './article.service';
import { UserContentService } from './user-content.service';
import { AuthService } from './auth.service';
import { NewsItem } from '../models/article.model';

const SEEN_KEY = 'signalhub.notifs.seenIds';
const SEEN_CAP = 400;

/**
 * Powiadomienia: newsy powiązane ze spółkami z watchlisty użytkownika.
 * Liczone po stronie klienta z /article/latest ∩ watchlist — bez zmian w backendzie.
 * Stan „przeczytane" trzymany lokalnie (zbiór ID) w localStorage.
 */
@Injectable({ providedIn: 'root' })
export class NotificationService {
  private articleService = inject(ArticleService);
  private userContent = inject(UserContentService);
  private auth = inject(AuthService);

  /** Newsy z obserwowanych spółek, od najnowszego. */
  readonly items = signal<NewsItem[]>([]);
  readonly loading = signal(false);
  private readonly seenIds = signal<Set<string>>(this.readSeen());

  /** Ile nieprzeczytanych (nowych) powiadomień. */
  readonly unreadCount = computed(() => {
    const seen = this.seenIds();
    return this.items().filter(n => !seen.has(n.id)).length;
  });

  /** Etykieta na plakietkę dzwonka: „", „3", „9+". */
  readonly badge = computed(() => {
    const n = this.unreadCount();
    return n === 0 ? '' : n > 9 ? '9+' : String(n);
  });

  /** Czy dany news jest nieprzeczytany (do wyróżnienia kropką). */
  isUnread(id: string): boolean {
    return !this.seenIds().has(id);
  }

  /** Pobiera watchlistę + najnowsze newsy i wyłuskuje te z obserwowanych spółek. */
  load(): void {
    if (!this.auth.isLoggedIn()) { this.items.set([]); return; }
    this.loading.set(true);
    forkJoin({
      watch: this.userContent.listWatchlist().pipe(catchError(() => of<string[]>([]))),
      latest: this.articleService.getLatestArticles().pipe(catchError(() => of<NewsItem[]>([]))),
    }).subscribe(({ watch, latest }) => {
      const watched = new Set(watch);
      const mine = latest
        .filter(n => (n.companies ?? []).some(c => watched.has(c.isin)))
        .sort((a, b) => this.ts(b.publishedAt) - this.ts(a.publishedAt));
      this.items.set(mine);
      this.loading.set(false);
    });
  }

  /** Oznacza wszystkie aktualne powiadomienia jako przeczytane. */
  markAllSeen(): void {
    const seen = this.seenIds();
    const toAdd = this.items().filter(n => !seen.has(n.id));
    // Nic nowego → nie ruszaj sygnału (inaczej nowy Set re-triggeruje effect = pętla).
    if (toAdd.length === 0) return;
    const next = new Set(seen);
    for (const n of toAdd) next.add(n.id);
    this.persist(next);
  }

  /** Reset po wylogowaniu (stan „przeczytane" zostaje w localStorage). */
  clear(): void {
    this.items.set([]);
  }

  private persist(ids: Set<string>): void {
    // ogranicz rozrost — zostaw ostatnie SEEN_CAP wpisów
    let arr = [...ids];
    if (arr.length > SEEN_CAP) arr = arr.slice(arr.length - SEEN_CAP);
    const capped = new Set(arr);
    this.seenIds.set(capped);
    try { localStorage.setItem(SEEN_KEY, JSON.stringify(arr)); } catch { /* tryb prywatny */ }
  }

  private readSeen(): Set<string> {
    try {
      const raw = localStorage.getItem(SEEN_KEY);
      return new Set(raw ? (JSON.parse(raw) as string[]) : []);
    } catch {
      return new Set();
    }
  }

  private ts(d: string | null): number {
    return d ? new Date(d).getTime() : 0;
  }
}
