import { Injectable, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, tap } from 'rxjs';
import { environment } from '../../../environments/environment';

const API = environment.apiUrl;

export interface Comment {
  id: string;
  username: string;
  content: string;
  createdAt: string;
  mine: boolean;
}

/**
 * Dane użytkownika: obserwowane spółki, zapisane artykuły, komentarze.
 * Zbiory ISIN/ID trzymane w sygnałach do szybkiego sprawdzania „czy obserwowane".
 */
@Injectable({ providedIn: 'root' })
export class UserContentService {
  private http = inject(HttpClient);

  readonly watchlist = signal<Set<string>>(new Set());
  readonly bookmarks = signal<Set<string>>(new Set());
  private watchlistLoaded = false;
  private bookmarksLoaded = false;

  // ── Watchlist ──────────────────────────────────────────────────────────────
  loadWatchlist(force = false): void {
    if (this.watchlistLoaded && !force) return;
    this.http.get<string[]>(`${API}/api/v1/watchlist`).subscribe({
      next: isins => { this.watchlist.set(new Set(isins)); this.watchlistLoaded = true; },
      error: () => { /* niezalogowany — ignorujemy */ },
    });
  }

  isWatched(isin: string): boolean {
    return this.watchlist().has(isin);
  }

  toggleWatch(isin: string): Observable<void> {
    const watched = this.isWatched(isin);
    const req = watched
      ? this.http.delete<void>(`${API}/api/v1/watchlist/${isin}`)
      : this.http.put<void>(`${API}/api/v1/watchlist/${isin}`, {});
    return req.pipe(tap(() => {
      const next = new Set(this.watchlist());
      if (watched) next.delete(isin); else next.add(isin);
      this.watchlist.set(next);
    }));
  }

  // ── Bookmarks ──────────────────────────────────────────────────────────────
  loadBookmarks(force = false): void {
    if (this.bookmarksLoaded && !force) return;
    this.http.get<string[]>(`${API}/api/v1/bookmarks`).subscribe({
      next: ids => { this.bookmarks.set(new Set(ids)); this.bookmarksLoaded = true; },
      error: () => { /* niezalogowany */ },
    });
  }

  isBookmarked(articleId: string): boolean {
    return this.bookmarks().has(articleId);
  }

  toggleBookmark(articleId: string): Observable<void> {
    const saved = this.isBookmarked(articleId);
    const req = saved
      ? this.http.delete<void>(`${API}/api/v1/bookmarks/${articleId}`)
      : this.http.put<void>(`${API}/api/v1/bookmarks/${articleId}`, {});
    return req.pipe(tap(() => {
      const next = new Set(this.bookmarks());
      if (saved) next.delete(articleId); else next.add(articleId);
      this.bookmarks.set(next);
    }));
  }

  /** Lista zapisanych (do strony „Zapisane") — świeżo z serwera. */
  listBookmarks(): Observable<string[]> {
    return this.http.get<string[]>(`${API}/api/v1/bookmarks`);
  }

  /** Lista obserwowanych ISIN (do strony „Obserwowane"). */
  listWatchlist(): Observable<string[]> {
    return this.http.get<string[]>(`${API}/api/v1/watchlist`);
  }

  // ── Komentarze ─────────────────────────────────────────────────────────────
  getComments(articleId: string): Observable<Comment[]> {
    return this.http.get<Comment[]>(`${API}/api/v1/comments/article/${articleId}`);
  }

  addComment(articleId: string, content: string): Observable<Comment> {
    return this.http.post<Comment>(`${API}/api/v1/comments/article/${articleId}`, { content });
  }

  deleteComment(id: string): Observable<void> {
    return this.http.delete<void>(`${API}/api/v1/comments/${id}`);
  }

  /** Reset po wylogowaniu. */
  clear(): void {
    this.watchlist.set(new Set());
    this.bookmarks.set(new Set());
    this.watchlistLoaded = false;
    this.bookmarksLoaded = false;
  }
}
