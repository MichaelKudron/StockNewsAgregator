import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './login.component.html',
  styleUrl: './login.component.scss',
})
export class LoginComponent {
  private auth = inject(AuthService);
  private router = inject(Router);
  private route = inject(ActivatedRoute);

  mode = signal<'login' | 'register'>('login');
  username = signal('');
  password = signal('');
  showPassword = signal(false);
  busy = signal(false);
  error = signal<string | null>(null);

  toggleMode(): void {
    this.mode.set(this.mode() === 'login' ? 'register' : 'login');
    this.error.set(null);
  }

  togglePassword(): void {
    this.showPassword.set(!this.showPassword());
  }

  submit(): void {
    const u = this.username().trim();
    const p = this.password();
    if (!u || !p) {
      this.error.set('Podaj nazwę użytkownika i hasło.');
      return;
    }
    if (this.mode() === 'register' && (u.length < 3 || p.length < 6)) {
      this.error.set('Login min. 3 znaki, hasło min. 6 znaków.');
      return;
    }

    this.busy.set(true);
    this.error.set(null);

    const call =
      this.mode() === 'login'
        ? this.auth.login(u, p)
        : this.auth.register(u, p);

    call.subscribe({
      next: () => {
        this.busy.set(false);
        const redirect = this.route.snapshot.queryParamMap.get('redirect') || '/pulpit';
        this.router.navigateByUrl(redirect);
      },
      error: err => {
        this.busy.set(false);
        if (err.status === 401) {
          this.error.set('Błędny login lub hasło.');
        } else if (err.status === 409) {
          this.error.set('Ta nazwa użytkownika jest już zajęta.');
        } else {
          this.error.set('Coś poszło nie tak. Spróbuj ponownie.');
        }
      },
    });
  }
}
