import { TestBed } from '@angular/core/testing';
import { Router, ROUTER_CONFIGURATION } from '@angular/router';
import { AppRoutingModule } from './app-routing.module';

describe('AppRoutingModule', () => {
  beforeEach(() => TestBed.configureTestingModule({ imports: [AppRoutingModule] }));

  it('names every page in the browser tab', () => {
    const routes = TestBed.inject(Router).config;
    const untitled = routes.filter(route => typeof route.title !== 'string' || !route.title.endsWith('MediRDV')).map(route => route.path);
    expect(untitled).toEqual([]);
    expect(routes.find(route => route.path === 'doctors')?.title).toBe('Trouver un médecin · MediRDV');
  });

  it('opens each new page at the top and scrolls to section links', () => {
    const config = TestBed.inject(ROUTER_CONFIGURATION);
    expect(config.scrollPositionRestoration).toBe('enabled');
    expect(config.anchorScrolling).toBe('enabled');
  });
});
