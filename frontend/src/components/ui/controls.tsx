import { useEffect, useId, useState, type ReactNode } from 'react';
import { useBlocker } from 'react-router-dom';
import { App, Button, Drawer, Input, Modal, Tag } from 'antd';
import { CloseOutlined, DownloadOutlined, FilterOutlined, SearchOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { apiClient } from '../../api/axios';
import { toApiError } from '../../api/errors';
import { useDebouncedValue } from '../../hooks/useDebouncedValue';
import { Sheet } from '../Sheet';
import { useIsCompact, useIsPhone } from './data';

export interface FilterDef {
  key: string;
  label: string;
  /** The control; `value` is the URL value ('' when unset). */
  render: (value: string, onChange: (value: string) => void) => ReactNode;
  /** Chip text for an active value. */
  chip?: (value: string) => string;
}

interface FilterBarProps {
  search?: { value: string; onChange: (value: string) => void; placeholder: string; label: string };
  filters?: FilterDef[];
  values?: Record<string, string>;
  onApply?: (patch: Record<string, string | null>) => void;
}

/**
 * Search plus filters (Design.md 7.1). Search is debounced 300 ms. From lg the filters sit inline;
 * below lg a Filter button opens FilterSheet and active filters show as removable chips.
 */
export const FilterBar = ({ search, filters = [], values = {}, onApply }: FilterBarProps) => {
  const { t } = useTranslation();
  const compact = useIsCompact();
  const [text, setText] = useState(search?.value ?? '');
  const debounced = useDebouncedValue(text);
  const [sheetOpen, setSheetOpen] = useState(false);
  const [draft, setDraft] = useState(values);

  useEffect(() => {
    if (search && debounced !== search.value) search.onChange(debounced);
    // only the debounced text triggers a URL update
  }, [debounced]);
  useEffect(() => setText(search?.value ?? ''), [search?.value]);

  const active = filters.filter((f) => values[f.key]);

  return (
    <div className="pp-filter-bar">
      <div className="pp-filter-bar__row">
        {search && (
          <Input
            allowClear
            className="pp-filter-bar__search"
            prefix={<SearchOutlined aria-hidden="true" />}
            placeholder={search.placeholder}
            aria-label={search.label}
            value={text}
            onChange={(e) => setText(e.target.value)}
            spellCheck={false}
            inputMode="search"
          />
        )}
        {compact && filters.length > 0 && (
          <Button
            icon={<FilterOutlined />}
            onClick={() => {
              setDraft(values);
              setSheetOpen(true);
            }}
            aria-haspopup="dialog"
          >
            {t('filters.button')}
            {active.length > 0 && <span className="pp-filter-bar__count">{active.length}</span>}
          </Button>
        )}
        {!compact &&
          filters.map((f) => (
            <label key={f.key} className="pp-filter-bar__inline">
              <span className="pp-visually-hidden">{f.label}</span>
              {f.render(values[f.key] ?? '', (value) => onApply?.({ [f.key]: value || null }))}
            </label>
          ))}
      </div>

      {compact && active.length > 0 && (
        <div className="pp-filter-bar__chips">
          {active.map((f) => (
            <Tag key={f.key} closable onClose={() => onApply?.({ [f.key]: null })} closeIcon={<CloseOutlined aria-label={t('filters.remove', { name: f.label })} />}>
              {f.chip ? f.chip(values[f.key]!) : values[f.key]}
            </Tag>
          ))}
        </div>
      )}

      <Sheet
        open={sheetOpen}
        onClose={() => setSheetOpen(false)}
        title={t('filters.title')}
        footer={
          <div className="pp-sheet-footer">
            <Button size="large" onClick={() => setDraft(Object.fromEntries(filters.map((f) => [f.key, ''])))}>
              {t('filters.clear')}
            </Button>
            <Button
              type="primary"
              size="large"
              onClick={() => {
                onApply?.(Object.fromEntries(filters.map((f) => [f.key, draft[f.key] || null])));
                setSheetOpen(false);
              }}
            >
              {t('filters.apply')}
            </Button>
          </div>
        }
      >
        <div className="pp-form-stack">
          {filters.map((f) => (
            <div key={f.key} className="pp-field">
              <span className="pp-field__label">{f.label}</span>
              {f.render(draft[f.key] ?? '', (value) => setDraft((d) => ({ ...d, [f.key]: value })))}
            </div>
          ))}
        </div>
      </Sheet>
    </div>
  );
};

/** The page's one primary action, sticky above the bottom nav on phone, inline from md (7.1). */
export const StickyActionBar = ({ children }: { children: ReactNode }) => <div className="pp-sticky-actions">{children}</div>;

interface ResponsiveSheetProps {
  open?: boolean;
  title: string;
  onClose: () => void;
  footer?: ReactNode;
  children: ReactNode;
  /** Unsaved changes: closing or leaving asks first (Design.md 1.5). */
  dirty?: boolean;
}

/**
 * Create/edit container: full-screen sheet below md, 480 px right drawer from md. Mount it from a
 * route so Back closes it (Design.md 6.2, 7.1).
 */
export const ResponsiveSheet = ({ open = true, title, onClose, footer, children, dirty = false }: ResponsiveSheetProps) => {
  const { t } = useTranslation();
  const phone = useIsPhone();
  const { modal } = App.useApp();
  const blocker = useBlocker(({ currentLocation, nextLocation }) => dirty && currentLocation.pathname !== nextLocation.pathname);

  useEffect(() => {
    if (blocker.state !== 'blocked') return;
    modal.confirm({
      title: t('unsaved.title'),
      content: t('unsaved.body'),
      okText: t('unsaved.leave'),
      cancelText: t('unsaved.stay'),
      okButtonProps: { danger: true },
      onOk: () => blocker.proceed(),
      onCancel: () => blocker.reset(),
    });
  }, [blocker, modal, t]);

  useEffect(() => {
    if (!dirty) return;
    const warn = (event: BeforeUnloadEvent) => event.preventDefault();
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, [dirty]);

  return (
    <Drawer
      open={open}
      onClose={onClose}
      title={title}
      footer={footer && <div className="pp-sheet-footer">{footer}</div>}
      placement={phone ? 'bottom' : 'right'}
      height={phone ? '100%' : undefined}
      width={phone ? undefined : 480}
      rootClassName="pp-sheet pp-responsive-sheet"
      closeIcon={<CloseOutlined aria-label={t('common.close')} />}
      destroyOnHidden
    >
      {children}
    </Drawer>
  );
};

/** Bottom sheet on phone, centred modal from md (Design.md 6.5 Confirmations). */
export const ConfirmSurface = ({
  open,
  title,
  onClose,
  footer,
  children,
}: {
  open: boolean;
  title: string;
  onClose: () => void;
  footer: ReactNode;
  children: ReactNode;
}) => {
  const phone = useIsPhone();
  return phone ? (
    <Sheet open={open} onClose={onClose} title={title} footer={<div className="pp-sheet-footer">{footer}</div>}>
      {children}
    </Sheet>
  ) : (
    <Modal open={open} onCancel={onClose} title={title} footer={<div className="pp-sheet-footer">{footer}</div>} destroyOnHidden>
      {children}
    </Modal>
  );
};

interface ConfirmDangerProps {
  open: boolean;
  title: string;
  consequences?: string[];
  /** Repeats the action name: "Block gym", not "Yes" (1.5). */
  confirmText: string;
  /** Destructive flows that require typing the exact name first. */
  requireTyping?: string;
  loading?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}

export const ConfirmDangerModal = ({ open, title, consequences, confirmText, requireTyping, loading, onConfirm, onCancel }: ConfirmDangerProps) => {
  const { t } = useTranslation();
  const [typed, setTyped] = useState('');
  useEffect(() => setTyped(''), [open]);
  const blocked = !!requireTyping && typed !== requireTyping;
  return (
    <ConfirmSurface
      open={open}
      title={title}
      onClose={onCancel}
      footer={
        <>
          <Button size="large" onClick={onCancel}>
            {t('common.cancel')}
          </Button>
          <Button size="large" type="primary" danger loading={loading} disabled={blocked} onClick={onConfirm}>
            {confirmText}
          </Button>
        </>
      }
    >
      {consequences && consequences.length > 0 && (
        <ul className="pp-consequences">
          {consequences.map((c) => (
            <li key={c}>{c}</li>
          ))}
        </ul>
      )}
      {requireTyping && (
        <label className="pp-field">
          <span className="pp-field__label">{t('confirm.typeToConfirm', { name: requireTyping })}</span>
          <Input value={typed} onChange={(e) => setTyped(e.target.value)} autoComplete="off" spellCheck={false} />
        </label>
      )}
    </ConfirmSurface>
  );
};

interface ReasonModalProps {
  open: boolean;
  title: string;
  description?: string;
  actionLabel: string;
  minLength?: number;
  maxLength?: number;
  loading?: boolean;
  danger?: boolean;
  /** Field label; defaults to "Reason". minLength 0 makes the note optional. */
  label?: string;
  /** Extra fields above the reason (the transfer target branch); `ready` false keeps the action disabled. */
  children?: ReactNode;
  ready?: boolean;
  onSubmit: (reason: string) => void;
  onCancel: () => void;
}

/** Reject / hold / block / transfer reason with a character counter (Design.md 7.1). */
export const ReasonModal = ({
  open,
  title,
  description,
  actionLabel,
  minLength = 5,
  maxLength = 500,
  loading,
  danger = true,
  label,
  children,
  ready = true,
  onSubmit,
  onCancel,
}: ReasonModalProps) => {
  const { t } = useTranslation();
  const inputId = useId();
  const [reason, setReason] = useState('');
  useEffect(() => setReason(''), [open]);
  const tooShort = reason.trim().length < minLength;
  return (
    <ConfirmSurface
      open={open}
      title={title}
      onClose={onCancel}
      footer={
        <>
          <Button size="large" onClick={onCancel}>
            {t('common.cancel')}
          </Button>
          <Button size="large" type="primary" danger={danger} loading={loading} disabled={tooShort || !ready} onClick={() => onSubmit(reason.trim())}>
            {actionLabel}
          </Button>
        </>
      }
    >
      {description && <p className="pp-muted">{description}</p>}
      {children}
      <div className="pp-field">
        <label className="pp-field__label" htmlFor={inputId}>
          {label ?? t('confirm.reason')}
          {minLength === 0 && <span className="pp-field__optional"> {t('form.optional')}</span>}
        </label>
        <Input.TextArea
          id={inputId}
          value={reason}
          onChange={(e) => setReason(e.target.value)}
          maxLength={maxLength}
          showCount
          autoSize={{ minRows: 3, maxRows: 6 }}
          aria-describedby={minLength > 0 ? `${inputId}-hint` : undefined}
        />
        {minLength > 0 && (
          <span id={`${inputId}-hint`} className="pp-field__hint">
            {t('confirm.reasonHint', { min: minLength })}
          </span>
        )}
      </div>
    </ConfirmSurface>
  );
};

interface DownloadButtonProps {
  url: string;
  /** Fallback name; the server's Content-Disposition filename wins when present. */
  fileName: string;
  /** Screen-specific text per error code, e.g. an expired import error file (NOT_FOUND). */
  errorText?: Partial<Record<string, string>>;
  label: string;
  block?: boolean;
  type?: 'primary' | 'default';
}

/**
 * Binary downloads (QR, poster, template, error file): fetched as a blob with the access token; an
 * error body is parsed as the JSON envelope and shown (Design.md 6.2, 7.1).
 */
export const DownloadButton = ({ url, fileName, errorText, label, block, type = 'default' }: DownloadButtonProps) => {
  const { message } = App.useApp();
  const { t } = useTranslation();
  const [busy, setBusy] = useState(false);
  const download = async () => {
    setBusy(true);
    try {
      const response = await apiClient.get<Blob>(url, { responseType: 'blob' });
      const href = URL.createObjectURL(response.data);
      const link = document.createElement('a');
      link.href = href;
      link.download = fileNameFrom(response.headers['content-disposition']) ?? fileName;
      link.click();
      setTimeout(() => URL.revokeObjectURL(href), 1000);
    } catch (error) {
      const apiError = toApiError(error);
      let code = apiError.code;
      let text = apiError.message;
      const body = (error as { response?: { data?: Blob } }).response?.data;
      if (body instanceof Blob) {
        try {
          const parsed = JSON.parse(await body.text());
          text = parsed.message ?? text;
          code = parsed.errorCode ?? code;
        } catch {
          // not JSON: keep the generic message
        }
      }
      void message.error(errorText?.[code] ?? text ?? t('errors.generic'), 5);
    } finally {
      setBusy(false);
    }
  };
  return (
    <Button icon={<DownloadOutlined />} loading={busy} onClick={() => void download()} block={block} type={type} size="large">
      {label}
    </Button>
  );
};

/** filename*=UTF-8''… or filename="…" from a Content-Disposition header. */
export const fileNameFrom = (header?: string): string | undefined => {
  if (!header) return undefined;
  const star = /filename\*=UTF-8''([^;]+)/i.exec(header);
  if (star) return decodeURIComponent(star[1]!.trim());
  return /filename="?([^";]+)"?/i.exec(header)?.[1]?.trim();
};
