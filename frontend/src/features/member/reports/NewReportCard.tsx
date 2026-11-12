import { Link } from 'react-router-dom';
import { CloseOutlined } from '@ant-design/icons';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Pulsy } from '../../memberApp/parts';
import { readFlag, writeFlag } from '../storage';
import { SEEN_KEY, useLatestReport } from './api';
import { usePeriodLabel } from './ReportsPage';
import './reports.css';

/** "Your weekly report is ready" on Today / Home (D97), once per new report until it is opened or closed. */
export const NewReportCard = () => {
  const { t } = useTranslation();
  const latest = useLatestReport().data;
  const label = usePeriodLabel();
  const [closed, setClosed] = useState(false);
  if (!latest || closed || readFlag('local', SEEN_KEY) === String(latest.id)) return null;
  const close = () => {
    writeFlag('local', SEEN_KEY, String(latest.id));
    setClosed(true);
  };
  return (
    <section className="pp-report-new" aria-labelledby="pp-report-new-title">
      <Pulsy size={40} />
      <Link to={`/app/me/reports/${latest.id}`} className="pp-report-new__text">
        <b id="pp-report-new-title">{t(latest.period === 'MONTH' ? 'member.reports.newMonth' : 'member.reports.newWeek')}</b>
        <small>{label(latest)}</small>
      </Link>
      <button type="button" className="pp-report-new__close" aria-label={t('member.reports.close')} onClick={close}>
        <CloseOutlined />
      </button>
    </section>
  );
};
