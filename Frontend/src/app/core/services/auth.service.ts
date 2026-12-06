import { Injectable, computed, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, tap } from 'rxjs';
import { environment } from '../../../environments/environment';

const API = environment.apiUrl;
const TOKEN_KEY = 'signalhub_token';

export interface AuthResponse {
  token: string;
  username: string;
  role: string;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private http = inject(HttpClient);

  /** Aktualny token (null gdy niezalogowany). */
  readonly token = signal<string | null>(this.loadToken());

  /** Dane zalogowanego użytkownika wyliczone z tokenu. */
  readonly currentUser = computed(() => {
    const t = this.token();
    if (!t) return null;
    const claims = this.decode(t);
    if (!claims) return null;
    // Wygasły token traktujemy jak brak logowania.
    if (claims['exp'] && claims['exp'] * 1000 < Date.now()) return null;
    return { username: claims['sub'] as string, role: claims['role'] as string };
  });

  readonly isLoggedIn = computed(() => this.currentUser() !== null);
  readonly isAdmin = computed(() => this.currentUser()?.role === 'ADMIN');

  login(username: string, password: string): Observable<AuthResponse> {
    return this.http
      .post<AuthResponse>(`${API}/api/v1/auth/login`, { username, password })
      .pipe(tap(res => this.store(res.token)));
  }

  register(username: string, password: string): Observable<AuthResponse> {
    return this.http
      .post<AuthResponse>(`${API}/api/v1/auth/register`, { username, password })
      .pipe(tap(res => this.store(res.token)));
  }

  logout(): void {
    localStorage.removeItem(TOKEN_KEY);
    this.token.set(null);
  }

  getToken(): string | null {
    return this.token();
  }

  // ── wewnętrzne ─────────────────────────────────────────────────────────────
  private store(token: string): void {
    localStorage.setItem(TOKEN_KEY, token);
    this.token.set(token);
  }

  private loadToken(): string | null {
    const t = localStorage.getItem(TOKEN_KEY);
    if (!t) return null;
    const claims = this.decode(t);
    // Odrzuć uszkodzony/wygasły token już przy starcie.
    if (!claims || (claims['exp'] && claims['exp'] * 1000 < Date.now())) {
      localStorage.removeItem(TOKEN_KEY);
      return null;
    }
    return t;
  }

  /** Dekoduje payload JWT (bez weryfikacji podpisu — to robi gateway). */
  private decode(token: string): Record<string, any> | null {
    try {
      const payload = token.split('.')[1];
      const json = atob(payload.replace(/-/g, '+').replace(/_/g, '/'));
      return JSON.parse(json);
    } catch {
      return null;
    }
  }
}
