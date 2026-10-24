import { useId, useState } from 'react';
import { Link } from 'react-router-dom';
import { Input } from 'antd';
import { SearchOutlined } from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Page } from '../../api/http';
import { useDebouncedValue } from '../../hooks/useDebouncedValue';
import { useStaff, type MemberListItem } from './api';
import './staff.css';

const MIN_CHARS = 2;
const RESULTS = 5;

/**
 * "Find a member" at the top of the staff Home (D63): name, phone or member code; the first few
 * matches open the member, "See all" opens the Members list with the search.
 */
export const MemberFinder = ({ branchId }: { branchId?: string }) => {
  const { t } = useTranslation();
  const { base } = useStaff();
  const id = useId();
  const [text, setText] = useState('');
  const needle = useDebouncedValue(text.trim(), 300);
  const enabled = needle.length >= MIN_CHARS;
  const results = useQuery({
    queryKey: ['staff', 'member-finder', needle, branchId ?? ''],
    queryFn: () => http.get<Page<MemberListItem>>('/manage/members', { search: needle, branchId, size: RESULTS }),
    enabled,
  });
  const items = enabled ? results.data?.items ?? [] : [];
  const all = `${base}/members?search=${encodeURIComponent(needle)}${branchId ? `&branchId=${branchId}` : ''}`;

  return (
    <section className="pp-finder" aria-labelledby={`${id}-label`}>
      <label id={`${id}-label`} htmlFor={id} className="pp-finder__label">
        {t('staff.finder.label')}
      </label>
      <Input
        id={id}
        size="large"
        allowClear
        prefix={<SearchOutlined aria-hidden="true" />}
        placeholder={t('staff.finder.placeholder')}
        value={text}
        onChange={(e) => setText(e.target.value)}
        autoComplete="off"
        spellCheck={false}
        aria-describedby={`${id}-status`}
      />
      <p id={`${id}-status`} className="pp-visually-hidden" role="status">
        {enabled && results.data ? t('staff.finder.count', { count: results.data.totalItems ?? 0 }) : ''}
      </p>
      {enabled && results.isSuccess && (
        <div className="pp-finder__results">
          {items.length ? (
            <ul className="pp-finder__list">
              {items.map((m) => (
                <li key={m.id}>
                  <Link to={`${base}/members/${m.id}`} className="pp-finder__row pp-pressable">
                    <span className="pp-finder__name">{m.fullName}</span>
                    <span className="pp-finder__meta">{[m.memberCode, m.phone, m.branchName].filter(Boolean).join(' · ')}</span>
                  </Link>
                </li>
              ))}
            </ul>
          ) : (
            <p className="pp-muted pp-finder__empty">{t('staff.finder.none', { q: needle })}</p>
          )}
          {(results.data?.totalItems ?? 0) > items.length && (
            <Link to={all} className="pp-text-link pp-pressable">
              {t('staff.finder.all', { count: results.data?.totalItems ?? 0 })}
            </Link>
          )}
        </div>
      )}
    </section>
  );
};
