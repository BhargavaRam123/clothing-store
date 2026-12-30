import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { NEVER } from 'rxjs';
import { App } from './app';
import { routes } from './app.routes';
import { HealthService } from './core/health.service';

describe('App', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter(routes),
        { provide: HealthService, useValue: { isUp: () => NEVER } },
      ],
    });
  });

  it('links the store name to the home page', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const link = (fixture.nativeElement as HTMLElement).querySelector('header a');
    expect(link?.textContent).toBe('Clothing Store');
    expect(link?.getAttribute('href')).toBe('/');
  });

  it.each(['/', '/no-such-page'])('shows the home page for %s', async (url) => {
    const harness = await RouterTestingHarness.create(url);
    expect(harness.routeNativeElement?.querySelector('h1')?.textContent).toContain('New clothes');
  });
});
