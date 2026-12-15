import { Component, ElementRef, HostListener, OnInit, inject, signal } from '@angular/core';
import { CommonModule, DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { NotificationService } from '../../core/services/notification.service';
import { ArticleSentiment } from '../../core/models/article.model';

@Component({
  selector: 'app-notification-bell',
  standalone: true,
  imports: [CommonModule, DatePipe, RouterLink],
  templateUrl: './notification-bell.component.html',
  styleUrl: './notification-bell.component.scss',
})
export class NotificationBellComponent implements OnInit {
  private notif = inject(NotificationService);
  private host = inject(ElementRef<HTMLElement>);

  readonly items = this.notif.items;
  readonly badge = this.notif.badge;
  readonly loading = this.notif.loading;

  readonly open = signal(false);
  /** ID newsów, które były nieprzeczytane w chwili otwarcia — do wyróżnienia „nowe". */
  private readonly justNew = signal<Set<string>>(new Set());

  ngOnInit(): void {
    this.notif.load();
  }

  toggle(): void {
    const willOpen = !this.open();
    this.open.set(willOpen);
    if (willOpen) {
      this.justNew.set(new Set(this.items().filter(n => this.notif.isUnread(n.id)).map(n => n.id)));
      this.notif.markAllSeen();
    }
  }

  close(): void {
    this.open.set(false);
  }

  isNew(id: string): boolean {
    return this.justNew().has(id);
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

  @HostListener('document:click', ['$event'])
  onDocumentClick(e: MouseEvent): void {
    if (this.open() && !this.host.nativeElement.contains(e.target as Node)) {
      this.close();
    }
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    if (this.open()) this.close();
  }
}
