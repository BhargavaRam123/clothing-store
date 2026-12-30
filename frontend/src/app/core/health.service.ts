import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { catchError, map, Observable, of } from 'rxjs';

interface HealthResponse {
  status: string;
}

@Injectable({ providedIn: 'root' })
export class HealthService {
  private readonly http = inject(HttpClient);

  isUp(): Observable<boolean> {
    return this.http.get<HealthResponse>('/api/health/readiness').pipe(
      map(({ status }) => status === 'UP'),
      catchError(() => of(false)),
    );
  }
}
