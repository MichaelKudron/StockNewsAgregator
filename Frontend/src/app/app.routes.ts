import { Routes } from '@angular/router';
import { adminGuard } from './core/guards/admin.guard';
import { authGuard } from './core/guards/auth.guard';

export const routes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    loadComponent: () =>
      import('./features/landing/landing.component').then(m => m.LandingComponent),
    title: 'SignalHub — agregator newsów giełdowych GPW',
  },
  {
    path: 'login',
    loadComponent: () =>
      import('./features/auth/login.component').then(m => m.LoginComponent),
    title: 'Logowanie — SignalHub',
  },
  {
    path: 'pulpit',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/dashboard/dashboard.component').then(
        m => m.DashboardComponent
      ),
    title: 'Pulpit — SignalHub',
  },
  {
    path: 'spolki',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/company-list/company-list.component').then(
        m => m.CompanyListComponent
      ),
    title: 'Spółki GPW',
  },
  {
    path: 'news',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/news-list/news-list.component').then(
        m => m.NewsListComponent
      ),
    title: 'Newsy — SignalHub',
  },
  {
    path: 'statystyki',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/stats/stats.component').then(m => m.StatsComponent),
    title: 'Statystyki — SignalHub',
  },
  {
    path: 'obserwowane',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/watchlist/watchlist-page.component').then(m => m.WatchlistPageComponent),
    title: 'Obserwowane — SignalHub',
  },
  {
    path: 'moje-newsy',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/my-news/my-news-page.component').then(m => m.MyNewsPageComponent),
    title: 'Moje newsy — SignalHub',
  },
  // stary odnośnik — przekierowanie na „Moje newsy"
  { path: 'zapisane', redirectTo: 'moje-newsy', pathMatch: 'full' },
  {
    path: 'company/:isin/news',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/news-list/news-list.component').then(
        m => m.NewsListComponent
      ),
    title: 'Newsy spółki — SignalHub',
  },
  {
    path: 'company/:isin',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/company-view/company-view.component').then(
        m => m.CompanyViewComponent
      ),
    title: 'Spółka — SignalHub',
  },
  {
    path: 'company/:isin/admin',
    canActivate: [adminGuard],
    loadComponent: () =>
      import('./features/company-admin/company-admin.component').then(
        m => m.CompanyAdminComponent
      ),
    title: 'Admin — SignalHub',
  },
  {
    path: 'article/:id',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/article-view/article-view.component').then(
        m => m.ArticleViewComponent
      ),
    title: 'Artykuł — SignalHub',
  },
  {
    path: 'import',
    canActivate: [adminGuard],
    loadComponent: () =>
      import('./features/import/import.component').then(
        m => m.ImportComponent
      ),
    title: 'Import — SignalHub',
  },
  {
    path: 'reprocess',
    canActivate: [adminGuard],
    loadComponent: () =>
      import('./features/reprocess/reprocess.component').then(
        m => m.ReprocessComponent
      ),
    title: 'Reprocess — SignalHub',
  },
  {
    path: 'status',
    canActivate: [adminGuard],
    loadComponent: () =>
      import('./features/pipeline/pipeline.component').then(m => m.PipelineComponent),
    title: 'Stan pipeline\'u — SignalHub',
  },
  {
    path: '**',
    loadComponent: () =>
      import('./features/not-found/not-found.component').then(m => m.NotFoundComponent),
    title: 'Nie znaleziono — SignalHub',
  },
];
