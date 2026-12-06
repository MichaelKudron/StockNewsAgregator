import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { forkJoin, of } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { UserContentService } from '../../core/services/user-content.service';
import { CompanyService } from '../../core/services/company.service';
import { Company } from '../../core/models/company.model';

@Component({
  selector: 'app-watchlist-page',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './watchlist-page.component.html',
  styleUrl: './watchlist-page.component.scss',
})
export class WatchlistPageComponent implements OnInit {
  private userContent = inject(UserContentService);
  private companyService = inject(CompanyService);

  companies = signal<Company[]>([]);
  loading = signal(true);
  error = signal(false);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.error.set(false);
    this.userContent.listWatchlist().subscribe({
      next: isins => {
        if (!isins.length) { this.companies.set([]); this.loading.set(false); return; }
        forkJoin(
          isins.map(isin =>
            this.companyService.getCompanyView(isin).pipe(catchError(() => of(null)))
          )
        ).subscribe({
          next: views => {
            this.companies.set(views.filter(v => v).map(v => v!.company));
            this.loading.set(false);
          },
          error: () => { this.error.set(true); this.loading.set(false); },
        });
      },
      error: () => { this.error.set(true); this.loading.set(false); },
    });
  }

  unwatch(isin: string): void {
    this.userContent.toggleWatch(isin).subscribe({
      next: () => this.companies.set(this.companies().filter(c => c.isin !== isin)),
      error: () => { /* ignore */ },
    });
  }
}
