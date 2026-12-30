import { TestBed } from '@angular/core/testing';
import { NEVER, Observable, of } from 'rxjs';
import { HealthService } from '../core/health.service';
import { Home } from './home';

async function statusText(isUp: Observable<boolean>): Promise<string> {
  TestBed.configureTestingModule({
    providers: [{ provide: HealthService, useValue: { isUp: () => isUp } }],
  });
  const fixture = TestBed.createComponent(Home);
  await fixture.whenStable();
  const element = fixture.nativeElement as HTMLElement;
  return element.querySelector('[role=status]')?.textContent?.trim() ?? '';
}

describe('Home', () => {
  it('says the store is online when the API is up', async () => {
    expect(await statusText(of(true))).toBe('The store is online.');
  });

  it('explains the problem when the API is down', async () => {
    expect(await statusText(of(false))).toContain("We can't reach the store");
  });

  it('shows progress while waiting for the API', async () => {
    expect(await statusText(NEVER)).toContain('Connecting');
  });
});
