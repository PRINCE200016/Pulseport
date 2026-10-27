import { useMemo, useState } from 'react';
import { Alert, App, Button, Popconfirm, Select, Switch } from 'antd';
import { AimOutlined, EnvironmentOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useTranslation } from 'react-i18next';
import { http } from '../../api/http';
import { Section } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/data';
import { ResponsiveSheet } from '../../components/ui/controls';
import { applyServerErrors, TextField } from '../../components/form/form';
import { directionsUrl } from '../../components/welcome/GymWelcome';
import { ownerApi, type Branch } from './api';
import '../../components/statusTag.css';

/** Google Maps links only, as the backend accepts (MapLinks.GOOGLE_MAPS_REGEX, D52). */
export const GOOGLE_MAPS_LINK = /^https:\/\/(maps\.app\.goo\.gl\/|goo\.gl\/maps\/|(www\.)?google\.(com|co\.in)\/maps|maps\.google\.(com|co\.in)\/)[^ <>"]*$/;
/** A phone fix less precise than this may point at the wrong building. */
export const ROUGH_FIX_METRES = 100;

const locationsKey = ['owner', 'branches', 'locations'] as const;

/** Punch-in area radius choices in metres (D69: 50 to 1000, default 200). */
export const GEOFENCE_RADII = [50, 100, 200, 300, 500, 1000];
// geofenceEnabled / geofenceRadiusM (D69) are newer than docs/openapi.json
type GeoBranch = Branch & { geofenceEnabled?: boolean | null; geofenceRadiusM?: number | null };
const geo = (b: Branch) => b as GeoBranch;

type Coordinates = { latitude: number; longitude: number; accuracy?: number };
type LocationState = 'exact' | 'link' | 'address' | 'none';

export const locationState = (b: Branch): LocationState =>
  b.latitude != null && b.longitude != null ? 'exact' : b.mapUrl ? 'link' : b.address ? 'address' : 'none';

// The shared status tag tones (Design.md 4.4): a dot and a label, never colour alone
const STATE_TONE: Record<LocationState, string> = { exact: 'success', link: 'success', address: 'warning', none: 'danger' };

/** "address, city" without repeating the city, as the server builds it (BranchAddresses). */
export const branchAddress = (b: Pick<Branch, 'address' | 'city'>) => {
  const address = b.address?.trim();
  const city = b.city?.trim();
  if (!address) return city ?? '';
  if (!city || address.toLowerCase().replace(/[\s,.]+$/, '').endsWith(city.toLowerCase())) return address;
  return `${address}, ${city}`;
};

/**
 * Owner › Gym page › Location and directions (D52). Each branch is its own place: the owner sets
 * its exact location once (from the phone while at the gym, or a Google Maps link), and the
 * Directions button on the welcome page and in the member app navigates there. Saves at once.
 */
export const BranchLocationSection = ({ gymName }: { gymName: string }) => {
  const { t } = useTranslation();
  const query = useQuery({ queryKey: locationsKey, queryFn: ownerApi.allBranches });
  const [editing, setEditing] = useState<Branch | null>(null);
  const branches = query.data?.items ?? [];

  return (
    <Section title={t('owner.location.title')}>
      <p className="pp-muted pp-flush">{t('owner.location.hint')}</p>
      {query.error ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : (
        <ul className="pp-location-list" aria-busy={query.isLoading}>
          {branches.map((b) => {
            const state = locationState(b);
            const url = directionsUrl({ gymName, address: branchAddress(b), latitude: b.latitude, longitude: b.longitude, mapUrl: b.mapUrl });
            return (
              <li key={b.id} className="pp-location-list__row">
                <div className="pp-location-list__text">
                  <strong>{b.name}</strong>
                  <span className="pp-muted">{branchAddress(b) || t('owner.location.noAddress')}</span>
                  <span className={`pp-status-tag pp-status-tag--${STATE_TONE[state]} pp-location-list__tag`}>
                    <span className="pp-status-tag__dot" aria-hidden="true" />
                    {t(`owner.location.state.${state}`)}
                  </span>
                  {geo(b).geofenceEnabled && (
                    <span className="pp-muted">{t('owner.location.geofence.on', { metres: geo(b).geofenceRadiusM ?? 200 })}</span>
                  )}
                </div>
                <div className="pp-location-list__actions">
                  {url && (
                    <a href={url} target="_blank" rel="noopener noreferrer" className="pp-location-list__test">
                      {t('owner.location.test')}
                    </a>
                  )}
                  <Button icon={<EnvironmentOutlined />} onClick={() => setEditing(b)}>
                    {state === 'exact' || state === 'link' ? t('owner.location.change') : t('owner.location.set')}
                  </Button>
                </div>
              </li>
            );
          })}
        </ul>
      )}
      {editing && <LocationSheet branch={editing} onClose={() => setEditing(null)} />}
    </Section>
  );
};

type Values = { mapUrl: string };

const LocationSheet = ({ branch, onClose }: { branch: Branch; onClose: () => void }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const saved: Coordinates | null =
    branch.latitude != null && branch.longitude != null ? { latitude: branch.latitude, longitude: branch.longitude } : null;
  // 'saved': the coordinates already stored; 'phone': a fix taken in this sheet
  const [coords, setCoords] = useState<{ value: Coordinates; source: 'saved' | 'phone' } | null>(
    saved ? { value: saved, source: 'saved' } : null,
  );
  const [locating, setLocating] = useState(false);
  const [gpsError, setGpsError] = useState<string | null>(null);
  const [fenceOn, setFenceOn] = useState(!!geo(branch).geofenceEnabled);
  const [radius, setRadius] = useState(geo(branch).geofenceRadiusM ?? 200);
  const fenceChanged = fenceOn !== !!geo(branch).geofenceEnabled || radius !== (geo(branch).geofenceRadiusM ?? 200);
  const schema = useMemo(
    () => z.object({ mapUrl: z.string().trim().max(500).refine((v) => !v || GOOGLE_MAPS_LINK.test(v), t('owner.location.linkInvalid')) }),
    [t],
  );
  const form = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { mapUrl: branch.mapUrl ?? '' } });

  const save = useMutation({
    mutationFn: (body: { latitude: number | null; longitude: number | null; mapUrl: string; geofenceEnabled?: boolean; geofenceRadiusM?: number }) =>
      http.put<Branch>(`/owner/branches/${branch.id}/location`, body),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ['owner', 'branches'] });
      void message.success(t('owner.location.saved'));
      onClose();
    },
    onError: (error) => {
      const apiError = applyServerErrors(error, form.setError, { toastOther: false });
      const radiusError = apiError.fieldErrors.find((f) => f.field === 'geofenceRadiusM');
      if (radiusError || !apiError.fieldErrors.length) void message.error(radiusError?.message ?? apiError.message ?? t('errors.generic'), 5);
    },
  });

  const locate = () => {
    setGpsError(null);
    if (!('geolocation' in navigator)) {
      setGpsError(t('owner.location.gpsUnsupported'));
      return;
    }
    setLocating(true);
    navigator.geolocation.getCurrentPosition(
      (position) => {
        setLocating(false);
        setCoords({
          value: {
            latitude: Number(position.coords.latitude.toFixed(6)),
            longitude: Number(position.coords.longitude.toFixed(6)),
            accuracy: Math.round(position.coords.accuracy),
          },
          source: 'phone',
        });
      },
      (error) => {
        setLocating(false);
        setGpsError(error.code === error.PERMISSION_DENIED ? t('owner.location.gpsDenied') : t('owner.location.gpsFailed'));
      },
      { enableHighAccuracy: true, timeout: 20000, maximumAge: 0 },
    );
  };

  const submit = form.handleSubmit(({ mapUrl }) => {
    const link = mapUrl.trim();
    // A new link replaces the stored coordinates, so the server reads the link's own pin
    const linkChanged = link !== (branch.mapUrl ?? '');
    const keep = coords && !(coords.source === 'saved' && linkChanged) ? coords.value : null;
    save.mutate({
      latitude: keep?.latitude ?? null,
      longitude: keep?.longitude ?? null,
      mapUrl: link,
      // Omitted keeps the stored punch-in area (D69)
      ...(fenceChanged ? { geofenceEnabled: fenceOn, geofenceRadiusM: radius } : {}),
    });
  });

  const hasSomething = locationState(branch) === 'exact' || locationState(branch) === 'link';
  const fix = coords?.value;

  return (
    <ResponsiveSheet
      title={t('owner.location.sheetTitle', { branch: branch.name })}
      onClose={onClose}
      dirty={form.formState.isDirty || coords?.source === 'phone' || fenceChanged}
      footer={
        <>
          {hasSomething && (
            <Popconfirm
              title={t('owner.location.removeConfirm')}
              okText={t('owner.location.remove')}
              okButtonProps={{ danger: true }}
              cancelText={t('common.cancel')}
              onConfirm={() => save.mutate({ latitude: null, longitude: null, mapUrl: '' })}
            >
              <Button danger size="large" type="text">
                {t('owner.location.remove')}
              </Button>
            </Popconfirm>
          )}
          <Button size="large" onClick={onClose}>
            {t('common.cancel')}
          </Button>
          <Button type="primary" size="large" loading={save.isPending} onClick={() => void submit()}>
            {t('owner.location.save')}
          </Button>
        </>
      }
    >
      <div className="pp-form-stack">
        <section className="pp-location-gps" aria-live="polite">
          <h4 className="pp-location-gps__title">{t('owner.location.gpsTitle')}</h4>
          <p className="pp-muted pp-flush">{t('owner.location.gpsHint')}</p>
          <Button icon={<AimOutlined />} size="large" loading={locating} onClick={locate}>
            {t('owner.location.useCurrent')}
          </Button>
          {gpsError && <Alert type="error" showIcon message={gpsError} />}
          {fix && (
            <div className="pp-location-gps__fix">
              <span>
                {coords?.source === 'phone'
                  ? t('owner.location.found', { metres: fix.accuracy ?? 0 })
                  : t('owner.location.current')}
              </span>
              <code>
                {fix.latitude}, {fix.longitude}
              </code>
              <a
                href={`https://www.google.com/maps/search/?api=1&query=${fix.latitude},${fix.longitude}`}
                target="_blank"
                rel="noopener noreferrer"
              >
                {t('owner.location.checkOnMap')}
              </a>
            </div>
          )}
          {coords?.source === 'phone' && (fix?.accuracy ?? 0) > ROUGH_FIX_METRES && (
            <Alert type="warning" showIcon message={t('owner.location.rough')} />
          )}
        </section>

        <p className="pp-location-or" aria-hidden="true">
          {t('owner.location.or')}
        </p>

        <TextField
          control={form.control}
          name="mapUrl"
          label={t('owner.location.link')}
          hint={t('owner.location.linkHint')}
          required={false}
          type="url"
          inputMode="url"
          maxLength={500}
          spellCheck={false}
          placeholder="https://maps.app.goo.gl/…"
        />

        <section className="pp-location-gps" aria-labelledby={`pp-fence-${branch.id}`}>
          <h4 className="pp-location-gps__title" id={`pp-fence-${branch.id}`}>
            {t('owner.location.geofence.title')}
          </h4>
          <p className="pp-muted pp-flush">{t('owner.location.geofence.hint')}</p>
          <label className="pp-location-fence">
            <Switch checked={fenceOn} disabled={!fix && !fenceOn} onChange={setFenceOn} />
            <span>{t('owner.location.geofence.toggle')}</span>
          </label>
          {!fix && <p className="pp-muted pp-flush">{t('owner.location.geofence.needsLocation')}</p>}
          {fenceOn && (
            <div className="pp-field">
              <label className="pp-field__label" htmlFor={`pp-fence-radius-${branch.id}`}>
                {t('owner.location.geofence.radius')}
              </label>
              <Select
                id={`pp-fence-radius-${branch.id}`}
                value={radius}
                onChange={setRadius}
                options={GEOFENCE_RADII.map((m) => ({ value: m, label: t('owner.location.geofence.metres', { metres: m }) }))}
              />
            </div>
          )}
        </section>
      </div>
    </ResponsiveSheet>
  );
};
