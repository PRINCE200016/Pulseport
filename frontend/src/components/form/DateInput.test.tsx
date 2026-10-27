import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import '../../i18n/i18n';
import { BirthDateSelects, DateInput } from './DateInput';

// jsdom has no layout, so the breakpoint check reports a phone: these are the phone inputs

describe('DateInput on a phone (Bug A)', () => {
  it("uses the phone's own date picker with limits, so nothing can run off the screen", () => {
    const onChange = vi.fn();
    render(<DateInput id="d" value="2026-10-27" onChange={onChange} min="2026-10-01" max="2026-10-31" />);
    const input = document.getElementById('d') as HTMLInputElement;
    expect(input.type).toBe('date');
    expect(input.min).toBe('2026-10-01');
    expect(input.max).toBe('2026-10-31');
    fireEvent.change(input, { target: { value: '2026-10-20' } });
    expect(onChange).toHaveBeenCalledWith('2026-10-20');
  });

  it('picks a month for month filters and keeps a value when it cannot be cleared', () => {
    const onChange = vi.fn();
    render(<DateInput id="m" picker="month" value="2026-10" allowClear={false} onChange={onChange} max="2026-10" />);
    const input = document.getElementById('m') as HTMLInputElement;
    expect(input.type).toBe('month');
    fireEvent.change(input, { target: { value: '' } });
    expect(onChange).toHaveBeenCalledWith('2026-10');
  });
});

describe('BirthDateSelects (Bug A)', () => {
  const Harness = ({ onValue }: { onValue: (v: string | null) => void }) => {
    const [value, setValue] = useState<string | null>(null);
    return (
      <BirthDateSelects
        id="dob"
        value={value}
        onChange={(v) => {
          setValue(v);
          onValue(v);
        }}
      />
    );
  };
  const choose = async (label: string, option: string) => {
    fireEvent.mouseDown(screen.getByRole('combobox', { name: label }));
    fireEvent.click(await screen.findByTitle(option));
  };

  it('offers years from 10 to 100 years ago, newest first, and sets the date once all three are chosen', async () => {
    const onValue = vi.fn();
    render(<Harness onValue={onValue} />);
    const year = new Date().getFullYear();
    fireEvent.mouseDown(screen.getByRole('combobox', { name: 'Year' }));
    const options = await screen.findAllByRole('option');
    expect(options[0]).toHaveTextContent(String(year - 10));
    fireEvent.click(await screen.findByTitle(String(year - 25)));
    expect(onValue).not.toHaveBeenCalled();
    await choose('Month', 'February');
    await choose('Day', '14');
    expect(onValue).toHaveBeenLastCalledWith(`${year - 25}-02-14`);
  });

  it('never makes an impossible date: 31 then February becomes the last day of February', async () => {
    const onValue = vi.fn();
    render(<Harness onValue={onValue} />);
    await choose('Year', '2000');
    await choose('Day', '31');
    await choose('Month', 'February');
    expect(onValue).toHaveBeenLastCalledWith('2000-02-29');
  });
});
