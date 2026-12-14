import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { RouterTestingModule } from '@angular/router/testing';
import { HomeComponent } from './home.component';

describe('HomeComponent', () => {
  let fixture: ComponentFixture<HomeComponent>;
  let root: HTMLElement;
  let navigate: jasmine.Spy;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [RouterTestingModule, ReactiveFormsModule], declarations: [HomeComponent] });
    navigate = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    fixture = TestBed.createComponent(HomeComponent);
    fixture.detectChanges();
    root = fixture.nativeElement as HTMLElement;
  });

  it('leads with the booking promise', () => {
    expect(root.querySelector('h1')?.textContent?.trim()).toBe('Le bon créneau, sans attendre.');
  });

  it('sends the typed search to the doctor list', () => {
    fixture.componentInstance.search.setValue('  cardiologue ');
    fixture.componentInstance.submitSearch();
    expect(navigate).toHaveBeenCalledWith(['/doctors'], { queryParams: { q: 'cardiologue' } });
  });

  it('searches when the visitor submits the real form', () => {
    const input = root.querySelector<HTMLInputElement>('#home-search')!;
    input.value = 'pédiatre';
    input.dispatchEvent(new Event('input'));
    const submit = new Event('submit', { cancelable: true });
    root.querySelector('form[role="search"]')!.dispatchEvent(submit);
    expect(navigate).toHaveBeenCalledWith(['/doctors'], { queryParams: { q: 'pédiatre' } });
    expect(submit.defaultPrevented).toBeTrue();
  });

  it('keeps the search within the length the server accepts', () => {
    expect(root.querySelector('#home-search')?.getAttribute('maxlength')).toBe('100');
  });

  it('only claims what cancellation really takes', () => {
    expect(root.textContent).not.toContain('en un clic');
  });

  it('opens the full list when the search is blank', () => {
    fixture.componentInstance.search.setValue('   ');
    fixture.componentInstance.submitSearch();
    expect(navigate).toHaveBeenCalledWith(['/doctors'], { queryParams: {} });
  });

  it('links each shortcut to its specialty', () => {
    const hrefs = Array.from(root.querySelectorAll<HTMLAnchorElement>('a[href^="/doctors?specialty="]')).map(link => link.getAttribute('href'));
    expect(hrefs.length).toBe(3);
    expect(hrefs[0]).toMatch(/4d4ab929-2358-44e2-8e06-7d57c8220a16$/);
    expect(hrefs[1]).toMatch(/781a661f-517c-4843-9f95-972a31d9e7b8$/);
    expect(hrefs[2]).toMatch(/d4b81482-33f2-4ba8-a9ed-7b0b8de7a182$/);
  });

  it('labels the preview as an example', () => {
    expect(root.querySelector('[data-testid="product-preview"]')?.textContent).toContain('Exemple');
  });

  it('puts the search before the preview', () => {
    const search = root.querySelector('form[role="search"]')!;
    const preview = root.querySelector('[data-testid="product-preview"]')!;
    expect(search.compareDocumentPosition(preview) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  });

  it('has the two sections the footer links to', () => {
    expect(root.querySelector('#rendez-vous h2')?.textContent?.trim()).toBe('Tous vos rendez-vous au même endroit');
    expect(root.querySelector('#gagner-du-temps h2')?.textContent?.trim()).toBe('Gagnez du temps');
  });

  it('makes no insurance claim', () => {
    expect(root.textContent).not.toMatch(/assurance/i);
  });
});
