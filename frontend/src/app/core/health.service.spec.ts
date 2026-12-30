import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { HealthService } from './health.service';

describe('HealthService', () => {
  let http: HttpTestingController;
  let service: HealthService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    service = TestBed.inject(HealthService);
  });

  afterEach(() => http.verify());

  it.each([
    ['UP', true],
    ['DOWN', false],
  ])('maps status %s to %s', async (status, expected) => {
    const result = firstValueFrom(service.isUp());
    http.expectOne('/api/health/readiness').flush({ status });
    expect(await result).toBe(expected);
  });

  it('reports down when the server cannot be reached', async () => {
    const result = firstValueFrom(service.isUp());
    http.expectOne('/api/health/readiness').error(new ProgressEvent('error'));
    expect(await result).toBe(false);
  });
});
