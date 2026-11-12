import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import App from './App';
import { config } from './config';
import { features, faq, tour } from './content';

beforeEach(() => localStorage.clear());
afterEach(cleanup);

describe('showcase', () => {
  it('renders the hero, the guided tour, every feature and the FAQ in English', () => {
    render(<App />);
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Run every branch from one place. Keep members coming back.');
    expect(screen.getByRole('link', { name: /See it in action/ }).getAttribute('href')).toBe('#tour');
    const tourSection = document.getElementById('tour')!;
    expect(within(tourSection).getAllByRole('listitem')).toHaveLength(tour.steps.length);
    for (const f of features) expect(screen.getByRole('heading', { name: f.title.en })).toBeTruthy();
    expect(screen.getAllByText(faq[0].q.en)).toHaveLength(1);
    expect(document.documentElement.lang).toBe('en');
  });

  it('switches to Hindi and remembers the choice', () => {
    render(<App />);
    fireEvent.click(screen.getByRole('button', { name: 'Read this page in Hindi' }));
    expect(screen.getByRole('heading', { level: 1 }).textContent).toContain('हर ब्रांच');
    expect(document.documentElement.lang).toBe('hi');
    expect(localStorage.getItem('syno-lang')).toBe('hi');
  });

  it('toggles dark mode', () => {
    render(<App />);
    const toggle = within(document.querySelector('header')!).getByRole('button', { name: 'Dark mode' });
    const before = document.documentElement.dataset.theme;
    fireEvent.click(toggle);
    expect(document.documentElement.dataset.theme).not.toBe(before);
    expect(localStorage.getItem('syno-theme')).toBe(document.documentElement.dataset.theme);
  });

  it('every screenshot has a size and loads lazily, except the hero', () => {
    render(<App />);
    const imgs = Array.from(document.querySelectorAll('img'));
    expect(imgs.length).toBeGreaterThan(5);
    for (const img of imgs) {
      expect(img.getAttribute('width')).toBeTruthy();
      expect(img.getAttribute('height')).toBeTruthy();
      expect(img.getAttribute('alt')).toBeTruthy();
    }
    const eager = imgs.filter((i) => i.getAttribute('loading') === 'eager');
    expect(eager).toHaveLength(2);
  });

  it('opens a screenshot in the lightbox and closes it with Escape', () => {
    render(<App />);
    fireEvent.click(screen.getAllByRole('button', { name: /Owner dashboard/ })[0]);
    expect(screen.getByRole('dialog')).toBeTruthy();
    fireEvent.keyDown(document, { key: 'Escape' });
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('switches a feature between screenshots and between laptop and phone', () => {
    render(<App />);
    const money = document.getElementById('f-money')!;
    fireEvent.click(within(money).getByRole('button', { name: 'Expenses' }));
    expect(within(money).getByRole('button', { name: 'Expenses' }).getAttribute('aria-pressed')).toBe('true');
    fireEvent.click(within(money).getByRole('button', { name: 'Phone' }));
    expect(money.querySelector('.feature__stage img')!.getAttribute('src')).toBe('/shots/owner-expenses-mobile.webp');
  });

  it('keeps optional blocks hidden while the config is empty and invents nothing', () => {
    render(<App />);
    expect(config.testimonials).toHaveLength(0);
    expect(document.getElementById('testimonials')).toBeNull();
    expect(document.getElementById('pricing')).toBeNull();
    expect(document.querySelector('.founder')).toBeNull();
    expect(screen.queryByText('Privacy')).toBeNull();
    const text = document.body.textContent ?? '';
    expect(text).not.toMatch(/\d+\s?%|★|rated|trusted by/i);
  });

  it('sends demo requests by email with a prefilled subject and body, and hides empty contact options', () => {
    render(<App />);
    const demo = screen.getAllByRole('link', { name: 'Book a free demo' })[0];
    const href = demo.getAttribute('href')!;
    expect(href.startsWith(`mailto:${config.contact.email}?subject=`)).toBe(true);
    expect(decodeURIComponent(href)).toContain('SYNO demo request');
    expect(decodeURIComponent(href)).toContain('Gym name:');
    expect(screen.queryByRole('link', { name: /^Call/ })).toBeNull();
    expect(document.querySelector('a[href^="https://wa.me"]')).toBeNull();
    expect(screen.getAllByRole('link', { name: 'Open the app' })[0].getAttribute('href')).toBe(config.APP_URL);
  });
});
