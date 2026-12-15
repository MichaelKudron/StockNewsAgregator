import { Component, inject } from '@angular/core';
import { RouterOutlet, RouterLink, RouterLinkActive, Router } from '@angular/router';
import { AuthService } from './core/services/auth.service';
import { ThemeService } from './core/services/theme.service';
import { UserContentService } from './core/services/user-content.service';
import { NotificationService } from './core/services/notification.service';
import { NotificationBellComponent } from './shared/notification-bell/notification-bell.component';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive, NotificationBellComponent],
  templateUrl: './app.component.html',
  styleUrl: './app.component.scss',
})
export class AppComponent {
  private auth = inject(AuthService);
  private router = inject(Router);
  private themeService = inject(ThemeService);
  private userContent = inject(UserContentService);
  private notifications = inject(NotificationService);

  isLoggedIn = this.auth.isLoggedIn;
  isAdmin = this.auth.isAdmin;
  currentUser = this.auth.currentUser;
  theme = this.themeService.theme;
  year = new Date().getFullYear();

  toggleTheme(): void {
    this.themeService.toggle();
  }

  logout(): void {
    this.auth.logout();
    this.userContent.clear();
    this.notifications.clear();
    this.router.navigateByUrl('/');
  }
}
