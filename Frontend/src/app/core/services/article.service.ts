import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, map } from 'rxjs';
import {
  Article,
  CompanyArticle,
  NewsItem,
  LinkedCompany,
  MarketMood,
  SentimentPoint,
  TrendingCompany,
} from '../models/article.model';
import { environment } from '../../../environments/environment';

/** ArticleService zwraca JSON w snake_case — mapujemy na camelCase */
interface CompanyArticleWire {
  article_id: string;
  article_title: string;
  sentiment: string;
  rationale: string | null;
  match_level: CompanyArticle['matchLevel'];
}

interface LinkedCompanyWire {
  isin: string;
  ticker: string;
  name: string;
}

interface NewsItemWire {
  id: string;
  title: string;
  source_code: string;
  summary: string | null;
  published_at: string | null;
  sentiment: NewsItem['sentiment'];
  companies: LinkedCompanyWire[] | null;
}

interface TrendingWire {
  name: string;
  ticker: string;
  isin: string;
  article_count: number;
}

export interface SentimentBreakdown {
  positive: number;
  negative: number;
  neutral: number;
  mixed: number;
}
export interface DayCount {
  day: string;
  count: number;
}
export interface Stats {
  articlesTotal: number;
  articlesToday: number;
  articlesLast7d: number;
  sentimentToday: SentimentBreakdown;
  sentimentLast7d: SentimentBreakdown;
  articlesPerDay: DayCount[];
}
interface StatsWire {
  articles_total: number;
  articles_today: number;
  articles_last7d: number;
  sentiment_today: SentimentBreakdown;
  sentiment_last7d: SentimentBreakdown;
  articles_per_day: DayCount[];
}

export interface PipelineStatus {
  fetched: number;
  matched: number;
  unmatched: number;
  processed: number;
  articlesTotal: number;
  lastFetchedAt: string | null;
  linksTotal: number;
  linksWithRationale: number;
}
interface PipelineStatusWire {
  fetched: number;
  matched: number;
  unmatched: number;
  processed: number;
  articles_total: number;
  last_fetched_at: string | null;
  links_total: number;
  links_with_rationale: number;
}

interface ArticleWire {
  id: string;
  source_code: string;
  source_type: string | null;
  url: string;
  title: string;
  summary: string | null;
  content: string | null;
  content_length: number;
  author: string | null;
  category: string | null;
  content_source: Article['contentSource'];
  published_at: string | null;
  fetched_at: string | null;
  processing_status: string | null;
}

@Injectable({
  providedIn: 'root',
})
export class ArticleService {
  private http = inject(HttpClient);
  private base = `${environment.articleApiUrl}/api/v1/article`;

  getCompanyArticles(companyId: string): Observable<CompanyArticle[]> {
    return this.http.get<CompanyArticleWire[]>(`${this.base}/company/${companyId}`).pipe(
      map(list =>
        list.map(a => ({
          articleId: a.article_id,
          articleTitle: a.article_title,
          sentiment: a.sentiment,
          rationale: a.rationale,
          matchLevel: a.match_level,
        }))
      )
    );
  }

  /** Ostatnie artykuły do listy newsów (GET /article/latest). */
  getLatestArticles(): Observable<NewsItem[]> {
    return this.http.get<NewsItemWire[]>(`${this.base}/latest`).pipe(
      map(list => list.map(n => ({
        id: n.id,
        title: n.title,
        sourceCode: n.source_code,
        summary: n.summary,
        publishedAt: n.published_at,
        sentiment: n.sentiment,
        companies: n.companies ?? [],
      })))
    );
  }

  /** Najnowsze PRZEanalizowane artykuły (dominujący sentyment poz/neg) — kolumny dobre/złe wieści. */
  getClassifiedArticles(): Observable<NewsItem[]> {
    return this.http.get<NewsItemWire[]>(`${this.base}/latest-classified`).pipe(
      map(list => list.map(n => ({
        id: n.id,
        title: n.title,
        sourceCode: n.source_code,
        summary: n.summary,
        publishedAt: n.published_at,
        sentiment: n.sentiment,
        companies: n.companies ?? [],
      })))
    );
  }

  /** Spółki powiązane z danym artykułem (chipy na stronie artykułu). */
  getArticleCompanies(articleId: string): Observable<LinkedCompany[]> {
    return this.http.get<LinkedCompanyWire[]>(`${this.base}/${articleId}/companies`);
  }

  /** Bilans sentymentu ostatnich artykułów — kafelek „Nastrój rynku". */
  getMarketMood(): Observable<MarketMood> {
    return this.http.get<MarketMood>(`${this.base}/sentiment-summary`);
  }

  /** Skumulowany sentyment w czasie — cały rynek lub jedna spółka (companyId). */
  getSentimentTimeline(companyId?: string): Observable<SentimentPoint[]> {
    const url = companyId
      ? `${this.base}/sentiment-timeline?companyId=${companyId}`
      : `${this.base}/sentiment-timeline`;
    return this.http.get<SentimentPoint[]>(url);
  }

  /** Newsy opublikowane danego dnia (drilldown z wykresu sentymentu). */
  getNewsByDay(date: string, companyId?: string): Observable<NewsItem[]> {
    let url = `${this.base}/by-day?date=${date}`;
    if (companyId) url += `&companyId=${companyId}`;
    return this.http.get<NewsItemWire[]>(url).pipe(
      map(list => list.map(n => ({
        id: n.id,
        title: n.title,
        sourceCode: n.source_code,
        summary: n.summary,
        publishedAt: n.published_at,
        sentiment: n.sentiment,
        companies: n.companies ?? [],
      })))
    );
  }

  /** Najczęściej opisywane spółki (top 5 wg liczby artykułów). */
  getTrendingCompanies(): Observable<TrendingCompany[]> {
    return this.http.get<TrendingWire[]>(`${this.base}/trending-companies`).pipe(
      map(list => list.map(c => ({
        name: c.name,
        ticker: c.ticker,
        isin: c.isin,
        articleCount: c.article_count,
      })))
    );
  }

  /** Wszystkie newsy powiązane ze spółką jako rich lista (podstrona newsów spółki). */
  getCompanyArticlesList(companyId: string): Observable<NewsItem[]> {
    return this.http.get<NewsItemWire[]>(`${this.base}/company/${companyId}/list`).pipe(
      map(list => list.map(n => ({
        id: n.id,
        title: n.title,
        sourceCode: n.source_code,
        summary: n.summary,
        publishedAt: n.published_at,
        sentiment: n.sentiment,
        companies: n.companies ?? [],
      })))
    );
  }

  /** Backfill: uzupełnia brakujące rationale (re-analiza sentymentu Bielikiem) na istniejących powiązaniach. */
  reprocess(): Observable<{ articles: number; status: string }> {
    return this.http.post<{ articles: number; status: string }>(`${this.base}/reprocess`, {});
  }

  /** Ile artykułów czeka na uzupełnienie uzasadnień (podgląd na stronie reprocess). */
  getReprocessPending(): Observable<number> {
    return this.http
      .get<{ pending: number }>(`${this.base}/reprocess/pending`)
      .pipe(map(r => r.pending));
  }

  /** Stan pipeline'u (panel administracyjny). */
  getPipelineStatus(): Observable<PipelineStatus> {
    return this.http.get<PipelineStatusWire>(`${this.base}/pipeline-status`).pipe(
      map(s => ({
        fetched: s.fetched,
        matched: s.matched,
        unmatched: s.unmatched,
        processed: s.processed,
        articlesTotal: s.articles_total,
        lastFetchedAt: s.last_fetched_at,
        linksTotal: s.links_total,
        linksWithRationale: s.links_with_rationale,
      }))
    );
  }

  /** Zbiorcze statystyki do strony „Statystyki". */
  getStats(): Observable<Stats> {
    return this.http.get<StatsWire>(`${this.base}/stats`).pipe(
      map(s => ({
        articlesTotal: s.articles_total,
        articlesToday: s.articles_today,
        articlesLast7d: s.articles_last7d,
        sentimentToday: s.sentiment_today,
        sentimentLast7d: s.sentiment_last7d,
        articlesPerDay: (s.articles_per_day ?? []).map(d => ({ day: d.day, count: d.count })),
      }))
    );
  }

  /** Kasuje artykuł wraz z powiązaniami (tylko admin — bramkowane na gatewayu). */
  deleteArticle(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${id}`);
  }

  getArticle(id: string): Observable<Article> {
    return this.http.get<ArticleWire>(`${this.base}/${id}`).pipe(
      map(a => ({
        id: a.id,
        sourceCode: a.source_code,
        sourceType: a.source_type,
        url: a.url,
        title: a.title,
        summary: a.summary,
        content: a.content,
        contentLength: a.content_length,
        author: a.author,
        category: a.category,
        contentSource: a.content_source,
        publishedAt: a.published_at,
        fetchedAt: a.fetched_at,
        processingStatus: a.processing_status,
      }))
    );
  }
}
