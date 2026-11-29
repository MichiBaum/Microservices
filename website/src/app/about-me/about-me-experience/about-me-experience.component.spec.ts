import { describe, it, expect, beforeEach } from 'vitest';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideTranslateService, TranslateService } from '@ngx-translate/core';
import { AboutMeExperienceComponent } from './about-me-experience.component';

describe('AboutMeExperienceComponent', () => {
  let component: AboutMeExperienceComponent;
  let fixture: ComponentFixture<AboutMeExperienceComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AboutMeExperienceComponent],
      providers: [
        provideTranslateService({
          fallbackLang: 'en',
          lang: 'en'
        })
      ]
    }).compileComponents();

    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('en', {
      'about-me': {
        experience: {
          'work-experience': 'Work Experience',
          work: {
            pinnatec: {
              role: 'Software Developer',
              company: 'Pinnatec AG',
              period: '04.2025 - Present'
            },
            'wuerth-engineer': {
              role: 'Application Engineer',
              company: 'Würth ITensis AG',
              period: '08.2021 - 04.2024'
            },
            'wuerth-apprentice': {
              role: 'Apprenticeship in Application Development (Informatiker EFZ)',
              company: 'Würth ITensis AG',
              period: '08.2017 - 07.2021'
            }
          },
          certificates: 'Certificates',
          'certificates-list': {
            'scrum-master': {
              title: 'Scrum Master',
              subtitle: 'Since November 2026',
              description: 'PSM I (Scrum.org)'
            }
          },
          'programming-languages-and-databases': 'Programming Languages & Databases',
          'platforms-and-tools': 'Platforms & tools',
          softskills: 'Softskills',
          'usage-time': 'Used for {{years}} years'
        }
      }
    });
    translate.use('en');

    fixture = TestBed.createComponent(AboutMeExperienceComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create the component', () => {
    expect(component).toBeTruthy();
  });

  it('should render work experience timeline including Pinnatec AG', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    const timeline = compiled.querySelector('p-timeline');
    expect(timeline).toBeTruthy();
    expect(compiled.textContent).toContain('Pinnatec AG');
    expect(compiled.textContent).toContain('Software Developer');
    expect(compiled.textContent).toContain('04.2025 - Present');
  });

  it('should render Scrum Master certificate card', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('Certificates');
    expect(compiled.textContent).toContain('Scrum Master');
    expect(compiled.textContent).toContain('Since November 2026');
    expect(compiled.textContent).toContain('PSM I (Scrum.org)');
  });
});
