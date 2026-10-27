import { useEffect, useId, useState } from 'react';
import { Button, Checkbox, Select, Upload } from 'antd';
import { InboxOutlined } from '@ant-design/icons';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../api/http';
import { toApiError } from '../../api/errors';
import { PageHeader } from '../../components/ui/Page';
import { DownloadButton } from '../../components/ui/controls';
import { useIsCompact } from '../../components/ui/data';
import { FadeIn } from '../../components/motion/motion';
import { useUrlState } from '../../hooks/useUrlState';
import { formatNumber } from '../../utils/format';
import { invalidateStaff, useOwnerBranches, useStaff, type ImportResult } from './api';
import { BranchScope, usePlanLimitModal } from './components';
import { PhoneMatchList } from './PhoneInUse';
import './staff.css';

const MAX_BYTES = 2 * 1024 * 1024;

/**
 * POST /manage/members/import/check (#7, D68): the import's outcome without saving anything. #14
 * (D82) adds the template columns, each rejected row's cells and bad cells, and a rows-to-fix file.
 */
export type ImportCheck = Schemas['ImportCheckDto'] & {
  columns?: { key: string; label: string }[] | null;
  errorFileId?: string | null;
  errors?: (Schemas['RowError'] & {
    values?: Record<string, string | null> | null;
    fieldErrors?: { field: string; message: string }[] | null;
  })[];
};

const fileSize = (bytes: number) =>
  bytes < 1024 * 1024 ? `${formatNumber(Math.ceil(bytes / 1024))} KB` : `${formatNumber(bytes / 1024 / 1024, { maximumFractionDigits: 1 })} MB`;

/** Bulk import as three real steps (Design.md 7.3 ImportWizard, 8.4). */
export const ImportPage = () => {
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  const compact = useIsCompact();
  const client = useQueryClient();
  const planLimit = usePlanLimitModal();
  const { values } = useUrlState(['branchId'] as const);
  const branches = useOwnerBranches(isOwner);
  const [branchId, setBranchId] = useState<string>(values.branchId);
  const [file, setFile] = useState<File | null>(null);
  const [errors, setErrors] = useState<{ file?: string; branchId?: string }>({});
  const [result, setResult] = useState<ImportResult | null>(null);
  // The file is checked first (#7); shared phones are imported only when staff tick the box
  const [check, setCheck] = useState<ImportCheck | null>(null);
  const [allowShared, setAllowShared] = useState(false);
  const branchFieldId = useId();
  useEffect(() => setBranchId(values.branchId), [values.branchId]);

  const send = <T,>(url: string, params: Record<string, string | boolean>) => {
    const body = new FormData();
    body.append('file', file!);
    return http.post<T>(url, body, { params: { ...(isOwner ? { branchId } : {}), ...params }, headers: { 'Content-Type': 'multipart/form-data' } });
  };
  const fail = (error: unknown) => {
    const apiError = toApiError(error);
    if (apiError.code === 'PLAN_LIMIT_REACHED') return void planLimit(apiError.message);
    const byField = Object.fromEntries(apiError.fieldErrors.map((f) => [f.field, f.message]));
    setErrors(
      byField.file || byField.branchId
        ? byField
        : apiError.code === 'NOT_FOUND'
          ? { branchId: apiError.message }
          : { file: apiError.message ?? t('errors.generic') },
    );
  };
  const checkFile = useMutation({
    mutationFn: () => send<ImportCheck>('/manage/members/import/check', {}),
    onSuccess: (data) => {
      setCheck(data);
      setAllowShared(false);
    },
    onError: fail,
  });
  const upload = useMutation({
    mutationFn: () => send<ImportResult>('/manage/members/import', allowShared ? { allowDuplicatePhones: true } : {}),
    onSuccess: (data) => {
      setResult(data);
      setFile(null);
      setCheck(null);
      invalidateStaff(client);
    },
    onError: fail,
  });

  const pick = (picked: File) => {
    setResult(null);
    setCheck(null);
    if (!picked.name.toLowerCase().endsWith('.xlsx')) setErrors({ file: t('staff.import.wrongType') });
    else if (picked.size > MAX_BYTES) setErrors({ file: t('staff.import.tooLarge') });
    else {
      setErrors({});
      setFile(picked);
    }
    return false;
  };

  const start = () => {
    if (isOwner && !branchId) return setErrors({ branchId: t('staff.import.branchRequired') });
    if (check) upload.mutate();
    else checkFile.mutate();
  };

  const activeBranches = (branches.data?.items ?? []).filter((b) => b.status === 'ACTIVE');

  return (
    <div className="pp-page">
      <PageHeader title={t('staff.import.title')} />
      <BranchScope />
      <ol className="pp-import-steps">
        <li className="pp-import-step">
          <h2 className="pp-import-step__title">{t('staff.import.step1')}</h2>
          <p className="pp-muted">{t('staff.import.step1Body')}</p>
          <DownloadButton url="/manage/members/import/template" fileName="syno-member-import-template.xlsx" label={t('staff.import.template')} block />
        </li>

        <li className="pp-import-step">
          <h2 className="pp-import-step__title">{t('staff.import.step2')}</h2>
          {isOwner && (
            <div className="pp-field">
              <label className="pp-field__label" htmlFor={branchFieldId}>
                {t('staff.import.branch')}
              </label>
              <Select
                id={branchFieldId}
                value={branchId || undefined}
                placeholder={t('staff.import.branchPlaceholder')}
                loading={branches.isLoading}
                status={errors.branchId ? 'error' : undefined}
                aria-invalid={!!errors.branchId}
                onChange={(v: string) => {
                  setBranchId(v);
                  setCheck(null);
                  setErrors((e) => ({ ...e, branchId: undefined }));
                }}
                options={activeBranches.map((b) => ({ value: String(b.id), label: b.name }))}
              />
              {errors.branchId && (
                <span className="pp-field__error" role="alert">
                  {errors.branchId}
                </span>
              )}
            </div>
          )}
          <div className="pp-field">
            <Upload.Dragger
              accept=".xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
              multiple={false}
              showUploadList={false}
              beforeUpload={pick}
              className="pp-import-drop"
            >
              <InboxOutlined className="pp-import-drop__icon" aria-hidden="true" />
              <span className="pp-import-drop__text">{compact ? t('staff.import.pick') : t('staff.import.drop')}</span>
              <span className="pp-field__hint">{t('staff.import.limits')}</span>
            </Upload.Dragger>
            {file && <p className="pp-import-file">{t('staff.import.selected', { name: file.name, size: fileSize(file.size) })}</p>}
            {errors.file && (
              <span className="pp-field__error" role="alert">
                {errors.file}
              </span>
            )}
          </div>
          {check && <ImportCheckView check={check} allowShared={allowShared} onAllowShared={setAllowShared} />}
          <Button type="primary" size="large" block disabled={!file} loading={upload.isPending || checkFile.isPending} onClick={start}>
            {checkFile.isPending
              ? t('staff.import.checking')
              : upload.isPending
                ? t('staff.import.importing')
                : check
                  ? t('staff.import.importNow')
                  : t('staff.import.check')}
          </Button>
          <p className="pp-field__hint">{t('staff.import.emailNote')}</p>
        </li>

        <li className="pp-import-step" aria-live="polite">
          <h2 className="pp-import-step__title">{t('staff.import.step3')}</h2>
          {result ? <ImportResultView result={result} /> : <p className="pp-muted">{t('staff.import.noResult')}</p>}
        </li>
      </ol>
    </div>
  );
};

/** The dry run's outcome: rows that import, rows skipped with why, and shared phones to confirm (#7). */
const ImportCheckView = ({ check, allowShared, onAllowShared }: { check: ImportCheck; allowShared: boolean; onAllowShared: (v: boolean) => void }) => {
  const { t } = useTranslation();
  const warnings = check.phoneWarnings ?? [];
  return (
    <FadeIn className="pp-import-check" aria-live="polite">
      <h3 className="pp-import-step__title">{t('staff.import.checkTitle')}</h3>
      <p className="pp-stat">{t('staff.import.checkCounts', { importable: formatNumber(check.importable ?? 0), total: formatNumber(check.totalRows ?? 0) })}</p>
      {check.memberSlotsLeft != null && (check.importable ?? 0) > check.memberSlotsLeft && (
        <p className="pp-field__error">{t('staff.import.slotsLeft', { count: check.memberSlotsLeft })}</p>
      )}
      {(check.rejected ?? 0) > 0 && (
        <>
          <p className="pp-muted">{t('staff.import.checkRejected', { count: check.rejected })}</p>
          <ul className="pp-import-rows" aria-label={t('staff.import.rejectedRows')}>
            {(check.errors ?? []).slice(0, 20).map((r) => (
              <RejectedRow key={`${r.row}-${r.reason}`} row={r} columns={check.columns ?? []} />
            ))}
          </ul>
          {check.errorFileId && (
            <>
              <DownloadButton
                url={`/manage/members/import/errors/${check.errorFileId}`}
                fileName="syno-import-rows-to-fix.xlsx"
                label={t('staff.import.downloadToFix')}
                block
              />
              <p className="pp-field__hint">{t('staff.import.fixHint')}</p>
            </>
          )}
        </>
      )}
      {warnings.length > 0 && (
        <div className="pp-phone-in-use">
          <p className="pp-phone-in-use__title">{t('staff.import.phoneWarnings', { count: warnings.length })}</p>
          <ul className="pp-phone-match">
            {warnings.slice(0, 20).map((w) => (
              <li key={w.row}>
                <span>
                  {t('staff.import.row', { row: w.row })}
                  {[w.email, w.phone].filter(Boolean).map((v) => ` · ${v}`)}
                </span>
                {w.sameAsRow != null && <p className="pp-muted">{t('staff.import.sameAsRow', { row: w.sameAsRow })}</p>}
                {w.match && <PhoneMatchList match={w.match} prefix="alsoUsedBy" />}
              </li>
            ))}
          </ul>
          <Checkbox checked={allowShared} onChange={(e) => onAllowShared(e.target.checked)}>
            {t('staff.import.importShared')}
          </Checkbox>
        </div>
      )}
    </FadeIn>
  );
};

/**
 * One rejected row (#14, D82): its cells with the bad ones in red and their own reason; a problem
 * with the whole row (member limit, repeated in the file) shows the row's reason instead.
 */
const RejectedRow = ({ row, columns }: { row: NonNullable<ImportCheck['errors']>[number]; columns: { key: string; label: string }[] }) => {
  const { t } = useTranslation();
  const bad = new Map((row.fieldErrors ?? []).map((f) => [f.field, f.message]));
  const values = row.values ?? null;
  return (
    <li className="pp-import-row">
      <p className="pp-import-row__head">
        {t('staff.import.row', { row: row.row })}
        {!bad.size && row.reason && <span className="pp-import-row__reason"> · {row.reason}</span>}
      </p>
      {values && columns.length > 0 ? (
        <dl className="pp-import-cells">
          {columns.map((c) => {
            const why = bad.get(c.key);
            return (
              <div key={c.key} className={`pp-import-cell${why ? ' pp-import-cell--bad' : ''}`}>
                <dt>{c.label}</dt>
                <dd>
                  <span className="pp-import-cell__value">{values[c.key] || '—'}</span>
                  {why && <span className="pp-import-cell__why">{why}</span>}
                </dd>
              </div>
            );
          })}
        </dl>
      ) : (
        bad.size === 0 && row.email && <p className="pp-muted pp-staff-truncate">{row.email}</p>
      )}
    </li>
  );
};

const ImportResultView = ({ result }: { result: ImportResult }) => {
  const { t } = useTranslation();
  const rows = result.errors ?? [];
  return (
    <FadeIn className="pp-import-result">
      <p className="pp-import-result__counts pp-stat">
        {t('staff.import.counts', { imported: formatNumber(result.imported ?? 0), rejected: formatNumber(result.rejected ?? 0) })}
      </p>
      {!!result.rejected && (
        <>
          <ul className="pp-staff-rows" aria-label={t('staff.import.rejectedRows')}>
            {rows.slice(0, 10).map((r) => (
              <li key={r.row}>
                <span>
                  {t('staff.import.row', { row: r.row })}
                  {r.email && <span className="pp-muted pp-staff-truncate"> · {r.email}</span>}
                </span>
                <span className="pp-muted">{r.reason}</span>
              </li>
            ))}
          </ul>
          {result.errorFileId && (
            <>
              <DownloadButton
                url={`/manage/members/import/errors/${result.errorFileId}`}
                fileName="syno-import-errors.xlsx"
                label={t('staff.import.downloadRejected')}
                block
              />
              <p className="pp-field__hint">{t('staff.import.errorFileHint')}</p>
            </>
          )}
        </>
      )}
    </FadeIn>
  );
};
