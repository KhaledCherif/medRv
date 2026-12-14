import { TestBed } from '@angular/core/testing';
import { RouterTestingModule } from '@angular/router/testing';
import { ProfileRequiredComponent } from './profile-required.component';

describe('ProfileRequiredComponent', () => {
  it('sends the doctor to the professional profile form', () => {
    TestBed.configureTestingModule({ imports: [RouterTestingModule], declarations: [ProfileRequiredComponent] });
    const fixture = TestBed.createComponent(ProfileRequiredComponent);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelector('h2')?.textContent?.trim()).toBe('Complétez votre profil professionnel');
    expect(root.querySelector('a[href="/doctor/profile"]')?.textContent?.trim()).toBe('Compléter mon profil');
  });
});
