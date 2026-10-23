import { useEffect, useId, useMemo, useRef, useState } from 'react';
import { App, Button, Checkbox, Input, Popconfirm, Switch } from 'antd';
import { ArrowLeftOutlined, ArrowRightOutlined, DeleteOutlined, EyeOutlined, PlusOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Controller, useFieldArray, useForm, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../api/http';
import { toApiError } from '../../api/errors';
import { PageHeader, PageSkeleton, Section } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/data';
import { ResponsiveSheet, StickyActionBar } from '../../components/ui/controls';
import { applyServerErrors, DateField, FieldShell, TextAreaField, TextField } from '../../components/form/form';
import { FACILITY_ICONS, GymWelcome, type PublicGymPage } from '../../components/welcome/GymWelcome';
import { ownerApi, ownerKeys, type GymProfile } from './api';
import { BranchLocationSection } from './BranchLocationSection';
import { LOGO_TYPES, logoIssue } from './GymLogoSection';
import { MOBILE, PhoneField, useUnsavedGuard } from './shared';
import './owner.css';

type GymPageDto = Schemas['GymPageDto'];
type GymPhoto = Schemas['GymPhotoDto'];
type Day = { day: string; closed: boolean; opens: string; closes: string };

export const FACILITIES = [
  'CARDIO', 'STRENGTH', 'FUNCTIONAL', 'PERSONAL_TRAINING', 'GROUP_CLASSES', 'YOGA', 'ZUMBA',
  'NUTRITION', 'STEAM_SAUNA', 'AIR_CONDITIONED', 'LOCKERS', 'SHOWERS', 'PARKING', 'WOMEN_FRIENDLY',
] as const;
const DAYS = ['MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT', 'SUN'] as const;
const DEFAULT_HOURS: Day[] = DAYS.map((day) => ({ day, closed: day === 'SUN', opens: '06:00', closes: '22:00' }));
export const pageKey = ['owner', 'gym-page'] as const;

type Values = {
  tagline: string;
  about: string;
  welcomeMessage: string;
  facilities: string[];
  hoursSet: boolean;
  openingHours: Day[];
  whatsapp: string;
  instagram: string;
  website: string;
  offerTitle: string;
  offerDetails: string;
  offerEndsOn?: string | null;
  showPrices: boolean;
};

const toValues = (p: GymPageDto): Values => ({
  tagline: p.tagline ?? '',
  about: p.about ?? '',
  welcomeMessage: p.welcomeMessage ?? '',
  facilities: p.facilities ?? [],
  hoursSet: (p.openingHours?.length ?? 0) === 7,
  openingHours:
    (p.openingHours?.length ?? 0) === 7
      ? p.openingHours!.map((d) => ({ day: d.day, closed: !!d.closed, opens: d.opens ?? '06:00', closes: d.closes ?? '22:00' }))
      : DEFAULT_HOURS,
  whatsapp: p.whatsapp ?? '',
  instagram: p.instagram ?? '',
  website: p.website ?? '',
  offerTitle: p.offerTitle ?? '',
  offerDetails: p.offerDetails ?? '',
  offerEndsOn: p.offerEndsOn ?? null,
  showPrices: p.showPrices ?? true,
});

/** Body of PUT /owner/gym-page from the form (blank text clears a field on the server). */
export const toRequest = (v: Values) => ({
  tagline: v.tagline.trim(),
  about: v.about.trim(),
  welcomeMessage: v.welcomeMessage.trim(),
  facilities: v.facilities,
  openingHours: v.hoursSet
    ? v.openingHours.map((d) => (d.closed ? { day: d.day, closed: true } : { day: d.day, closed: false, opens: d.opens, closes: d.closes }))
    : [],
  whatsapp: v.whatsapp.trim(),
  instagram: v.instagram.trim(),
  website: v.website.trim(),
  offerTitle: v.offerTitle.trim(),
  offerDetails: v.offerDetails.trim(),
  offerEndsOn: v.offerEndsOn || null,
  showPrices: v.showPrices,
});

/** Owner › Gym page (Design.md 8.9, add-on W1): what members see when they scan a branch QR. */
export const GymPagePage = () => {
  const query = useQuery({ queryKey: pageKey, queryFn: () => http.get<GymPageDto>('/owner/gym-page') });
  const gym = useQuery({ queryKey: ownerKeys.gym, queryFn: ownerApi.gym });

  if (query.isLoading || gym.isLoading) return <PageSkeleton variant="form" />;
  if (query.error || !query.data) return <QueryError error={query.error} onRetry={() => void query.refetch()} />;
  return <Editor page={query.data} gym={gym.data} />;
};

const Editor = ({ page, gym }: { page: GymPageDto; gym?: GymProfile }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const [previewing, setPreviewing] = useState(false);
  const schema = useMemo(
    () =>
      z
        .object({
          tagline: z.string().max(120, t('owner.form.maxLength', { max: 120 })),
          about: z.string().max(2000, t('owner.form.maxLength', { max: 2000 })),
          welcomeMessage: z.string().max(500, t('owner.form.maxLength', { max: 500 })),
          facilities: z.array(z.string()),
          hoursSet: z.boolean(),
          openingHours: z.array(z.object({ day: z.string(), closed: z.boolean(), opens: z.string(), closes: z.string() })),
          whatsapp: z.string().trim().refine((v) => !v || MOBILE.test(v), t('form.invalidPhone')),
          instagram: z.string().trim().refine((v) => !v || /^@?[A-Za-z0-9._]{1,30}$/.test(v), t('owner.page.instagramInvalid')),
          website: z.string().trim().max(200).refine((v) => !v || /^https:\/\/[^ <>"]+$/.test(v), t('owner.page.websiteInvalid')),
          offerTitle: z.string().max(80, t('owner.form.maxLength', { max: 80 })),
          offerDetails: z.string().max(300, t('owner.form.maxLength', { max: 300 })),
          offerEndsOn: z.string().nullish(),
          showPrices: z.boolean(),
        })
        .superRefine((v, ctx) => {
          if (!v.hoursSet) return;
          v.openingHours.forEach((d, i) => {
            if (!d.closed && !(d.opens && d.closes && d.closes > d.opens)) {
              ctx.addIssue({ code: 'custom', path: ['openingHours', i, 'closes'], message: t('owner.page.closesAfterOpens') });
            }
          });
        }),
    [t],
  );
  const form = useForm<Values>({ resolver: zodResolver(schema), defaultValues: toValues(page) });
  const hours = useFieldArray({ control: form.control, name: 'openingHours' });
  const values = useWatch({ control: form.control }) as Values;
  useEffect(() => form.reset(toValues(page)), [page, form]);
  useUnsavedGuard(form.formState.isDirty);

  const plans = useQuery({
    queryKey: ['owner', 'plans', 'preview'],
    queryFn: () => ownerApi.plans({ active: true, size: 100 }),
    enabled: previewing,
  });

  const save = useMutation({
    mutationFn: (v: Values) => http.put<GymPageDto>('/owner/gym-page', toRequest(v)),
    onSuccess: (saved) => {
      client.setQueryData(pageKey, saved);
      form.reset(toValues(saved));
      void message.success(t('owner.page.saved'));
    },
    onError: (error) => applyServerErrors(error, form.setError),
  });

  const request = toRequest(values);
  const preview: PublicGymPage = {
    gymCode: gym?.gymCode,
    logoUrl: gym?.logoUrl,
    tagline: request.tagline || undefined,
    about: request.about || undefined,
    welcomeMessage: request.welcomeMessage || undefined,
    facilities: request.facilities,
    openingHours: request.openingHours,
    instagram: values.instagram.replace(/^@/, '') || undefined,
    whatsapp: values.whatsapp || undefined,
    website: values.website || undefined,
    offer: values.offerTitle.trim()
      ? { title: values.offerTitle.trim(), details: values.offerDetails.trim() || undefined, endsOn: values.offerEndsOn || undefined }
      : undefined,
    photos: (page.photos ?? []).map((p) => ({ url: p.url, caption: p.caption })),
    plans: (plans.data?.items ?? []).map((p) => ({
      name: p.name,
      durationDays: p.durationDays ?? 0,
      price: values.showPrices ? p.price : undefined,
      accessType: p.accessType,
    })),
  };

  return (
    <div className="pp-page pp-narrow">
      <PageHeader
        title={t('nav.gymPage')}
        subtitle={t('owner.page.subtitle')}
        actions={
          <Button icon={<EyeOutlined />} onClick={() => setPreviewing(true)}>
            {t('owner.page.preview')}
          </Button>
        }
      />
      <PhotosSection photos={page.photos ?? []} max={page.maxPhotos ?? 6} />
      <BranchLocationSection gymName={gym?.name ?? ''} />

      <form onSubmit={form.handleSubmit((v) => save.mutate(v))} noValidate className="pp-form-stack">
        <Section title={t('owner.page.introTitle')}>
          <TextField control={form.control} name="tagline" label={t('owner.page.tagline')} hint={t('owner.page.taglineHint')} required={false} maxLength={120} />
          <TextAreaField control={form.control} name="welcomeMessage" label={t('owner.page.welcomeMessage')} hint={t('owner.page.welcomeHint')} required={false} maxLength={500} />
          <TextAreaField control={form.control} name="about" label={t('owner.page.about')} required={false} maxLength={2000} />
        </Section>

        <Section title={t('welcome.facilities')}>
          <Controller
            control={form.control}
            name="facilities"
            render={({ field }) => (
              <Checkbox.Group className="pp-facility-picker" value={field.value} onChange={(v) => field.onChange(v as string[])} aria-label={t('welcome.facilities')}>
                {FACILITIES.map((f) => (
                  <Checkbox key={f} value={f} className="pp-facility-option">
                    <span aria-hidden="true">{FACILITY_ICONS[f]}</span> {t(`welcome.facility.${f}`)}
                  </Checkbox>
                ))}
              </Checkbox.Group>
            )}
          />
        </Section>

        <Section
          title={t('welcome.hours')}
          action={
            <Controller
              control={form.control}
              name="hoursSet"
              render={({ field }) => <Switch checked={field.value} onChange={field.onChange} aria-label={t('owner.page.showHours')} />}
            />
          }
        >
          {!values.hoursSet ? (
            <p className="pp-muted pp-flush">{t('owner.page.hoursOff')}</p>
          ) : (
            <>
              <ul className="pp-hours-editor">
                {hours.fields.map((d, i) => (
                  <li key={d.id} className="pp-hours-editor__row">
                    <span className="pp-hours-editor__day">{t(`welcome.day.${d.day}`)}</span>
                    <Controller
                      control={form.control}
                      name={`openingHours.${i}.closed`}
                      render={({ field }) => (
                        <Checkbox checked={!field.value} onChange={(e) => field.onChange(!e.target.checked)}>
                          {t('owner.page.open')}
                        </Checkbox>
                      )}
                    />
                    {!values.openingHours?.[i]?.closed && (
                      <span className="pp-hours-editor__times">
                        <Controller
                          control={form.control}
                          name={`openingHours.${i}.opens`}
                          render={({ field }) => (
                            <Input {...field} type="time" aria-label={t('owner.page.opensOn', { day: t(`welcome.day.${d.day}`) })} />
                          )}
                        />
                        <span aria-hidden="true">–</span>
                        <Controller
                          control={form.control}
                          name={`openingHours.${i}.closes`}
                          render={({ field, fieldState }) => (
                            <Input
                              {...field}
                              type="time"
                              status={fieldState.error ? 'error' : undefined}
                              aria-invalid={!!fieldState.error}
                              aria-label={t('owner.page.closesOn', { day: t(`welcome.day.${d.day}`) })}
                            />
                          )}
                        />
                      </span>
                    )}
                    {form.formState.errors.openingHours?.[i]?.closes && (
                      <p className="pp-field__error pp-hours-editor__error" role="alert">
                        {form.formState.errors.openingHours[i]!.closes!.message}
                      </p>
                    )}
                  </li>
                ))}
              </ul>
              <Button
                type="link"
                onClick={() => {
                  const monday = form.getValues('openingHours.0');
                  DAYS.slice(1, 6).forEach((_, j) =>
                    form.setValue(`openingHours.${j + 1}`, { ...monday, day: DAYS[j + 1]! }, { shouldDirty: true }),
                  );
                }}
              >
                {t('owner.page.copyMonday')}
              </Button>
            </>
          )}
        </Section>

        <Section title={t('owner.page.linksTitle')}>
          <PhoneField control={form.control} name="whatsapp" label={t('welcome.whatsapp')} required={false} />
          <TextField control={form.control} name="instagram" label={t('owner.page.instagram')} hint={t('owner.page.instagramHint')} required={false} maxLength={31} spellCheck={false} />
          <TextField control={form.control} name="website" label={t('welcome.website')} hint={t('owner.page.websiteHint')} required={false} type="url" inputMode="url" maxLength={200} spellCheck={false} />
        </Section>

        <Section title={t('owner.page.offerTitle')}>
          <p className="pp-muted pp-flush">{t('owner.page.offerHint')}</p>
          <TextField control={form.control} name="offerTitle" label={t('owner.page.offerName')} required={false} maxLength={80} />
          <TextAreaField control={form.control} name="offerDetails" label={t('owner.page.offerDetails')} required={false} maxLength={300} />
          <DateField control={form.control} name="offerEndsOn" label={t('owner.page.offerEnds')} required={false} />
        </Section>

        <Section title={t('welcome.plans')}>
          <Controller
            control={form.control}
            name="showPrices"
            render={({ field }) => (
              <FieldShell label={t('owner.page.showPrices')} hint={t('owner.page.showPricesHint')} required={false}>
                {({ inputId }) => <Switch id={inputId} checked={field.value} onChange={field.onChange} />}
              </FieldShell>
            )}
          />
        </Section>

        <StickyActionBar>
          <Button type="primary" size="large" htmlType="submit" loading={save.isPending}>
            {t('owner.page.save')}
          </Button>
        </StickyActionBar>
      </form>

      <ResponsiveSheet open={previewing} title={t('owner.page.previewTitle')} onClose={() => setPreviewing(false)}>
        <p className="pp-muted">{t('owner.page.previewHint')}</p>
        <div className="pp-page-preview">
          <GymWelcome gymName={gym?.name ?? ''} page={preview} preview />
        </div>
      </ResponsiveSheet>
    </div>
  );
};

/** Photos change at once (no Save): add, caption, move, remove (Design.md 8.9). */
const PhotosSection = ({ photos, max }: { photos: GymPhoto[]; max: number }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const input = useRef<HTMLInputElement>(null);
  const errorId = useId();
  const [error, setError] = useState<string | null>(null);

  const done = (saved: GymPageDto, text?: string) => {
    client.setQueryData<GymPageDto>(pageKey, (old) => (old ? { ...old, photos: saved.photos } : saved));
    setError(null);
    if (text) void message.success(text);
  };
  const failed = (e: unknown) => {
    const apiError = toApiError(e);
    if (apiError.code === 'OFFLINE') return;
    setError(
      apiError.code === 'STORAGE_UNAVAILABLE'
        ? t('owner.logo.unavailable')
        : apiError.fieldErrors[0]?.message ?? apiError.message ?? t('errors.generic'),
    );
  };

  const add = useMutation({
    mutationFn: (file: File) => {
      const body = new FormData();
      body.append('file', file);
      return http.post<GymPageDto>('/owner/gym-page/photos', body, { headers: { 'Content-Type': 'multipart/form-data' } });
    },
    onSuccess: (saved) => done(saved, t('owner.page.photoAdded')),
    onError: failed,
  });
  const caption = useMutation({
    mutationFn: ({ id, text }: { id: number; text: string }) => http.patch<GymPageDto>(`/owner/gym-page/photos/${id}`, { caption: text }),
    onSuccess: (saved) => done(saved),
    onError: failed,
  });
  const order = useMutation({
    mutationFn: (ids: number[]) => http.put<GymPageDto>('/owner/gym-page/photos/order', { photoIds: ids }),
    onSuccess: (saved) => done(saved),
    onError: failed,
  });
  const remove = useMutation({
    mutationFn: (id: number) => http.delete<GymPageDto>(`/owner/gym-page/photos/${id}`),
    onSuccess: (saved) => done(saved, t('owner.page.photoRemoved')),
    onError: failed,
  });

  const move = (index: number, by: -1 | 1) => {
    const ids = photos.map((p) => p.id!);
    const target = index + by;
    [ids[index], ids[target]] = [ids[target]!, ids[index]!];
    order.mutate(ids);
  };

  const choose = (file?: File) => {
    if (!file) return;
    const issue = logoIssue(file);
    if (issue) return setError(t(issue));
    add.mutate(file);
  };

  return (
    <Section title={t('owner.page.photosTitle', { count: photos.length, max })}>
      <p className="pp-muted pp-flush">{t('owner.page.photosHint')}</p>
      <ul className="pp-photo-grid">
        {photos.map((p, i) => (
          <li key={p.id} className="pp-photo-tile">
            <img src={p.url} alt={p.caption || t('owner.page.photoN', { n: i + 1 })} />
            {i === 0 && <span className="pp-photo-tile__cover">{t('owner.page.cover')}</span>}
            <Input
              defaultValue={p.caption ?? ''}
              maxLength={80}
              placeholder={t('owner.page.caption')}
              aria-label={t('owner.page.captionFor', { n: i + 1 })}
              onBlur={(e) => e.target.value !== (p.caption ?? '') && caption.mutate({ id: p.id!, text: e.target.value })}
            />
            <div className="pp-photo-tile__actions">
              <Button size="small" icon={<ArrowLeftOutlined />} disabled={i === 0 || order.isPending} onClick={() => move(i, -1)} aria-label={t('owner.page.moveEarlier', { n: i + 1 })} />
              <Button size="small" icon={<ArrowRightOutlined />} disabled={i === photos.length - 1 || order.isPending} onClick={() => move(i, 1)} aria-label={t('owner.page.moveLater', { n: i + 1 })} />
              <Popconfirm
                title={t('owner.page.removePhoto')}
                okText={t('owner.logo.remove')}
                cancelText={t('common.cancel')}
                okButtonProps={{ danger: true }}
                onConfirm={() => remove.mutate(p.id!)}
              >
                <Button size="small" danger icon={<DeleteOutlined />} aria-label={t('owner.page.removePhotoN', { n: i + 1 })} />
              </Popconfirm>
            </div>
          </li>
        ))}
        {photos.length < max && (
          <li className="pp-photo-tile pp-photo-tile--add">
            <input
              ref={input}
              type="file"
              accept={LOGO_TYPES.join(',')}
              className="pp-visually-hidden"
              tabIndex={-1}
              aria-hidden="true"
              onChange={(e) => {
                choose(e.target.files?.[0]);
                e.target.value = '';
              }}
            />
            <Button icon={<PlusOutlined />} loading={add.isPending} onClick={() => input.current?.click()} aria-describedby={error ? errorId : undefined}>
              {t('owner.page.addPhoto')}
            </Button>
          </li>
        )}
      </ul>
      {error && (
        <p id={errorId} className="pp-field__error" role="alert">
          {error}
        </p>
      )}
    </Section>
  );
};
