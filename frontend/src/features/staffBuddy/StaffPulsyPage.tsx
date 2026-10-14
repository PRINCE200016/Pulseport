import { useEffect, useRef, useState } from 'react';
import { Button, Input } from 'antd';
import { DeleteOutlined, SendOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { toApiError } from '../../api/errors';
import { toast } from '../../app/navigation';
import { PageHeader, PageSkeleton } from '../../components/ui/Page';
import { ConfirmDangerModal } from '../../components/ui/controls';
import { formatNumber } from '../../utils/format';
import {
  INTENTS,
  pulsyKeys,
  useClearStaffChat,
  useStaffChat,
  useStaffConsent,
  useStaffMessages,
  useStaffUsage,
  type StaffIntent,
  type StaffReply,
} from './api';
import { PulsyActions, PulsyBubble, PulsyDraft, useStaffRole } from './PulsyParts';
import { useQueryClient } from '@tanstack/react-query';
import './staffBuddy.css';

const MAX_CHARS = 1000;

/**
 * Staff Pulsy (M6.5, D38): quick questions answered at once from the figures, free questions answered
 * by the AI (numbers only; never member data), action buttons and drafts. Pulsy never changes data.
 */
const StaffPulsyPage = () => {
  const { t } = useTranslation();
  const role = useStaffRole();
  const client = useQueryClient();
  const usage = useStaffUsage();
  const messages = useStaffMessages();
  const chat = useStaffChat();
  const consent = useStaffConsent();
  const clear = useClearStaffChat();
  const [text, setText] = useState('');
  const [last, setLast] = useState<StaffReply | null>(null);
  const [confirmClear, setConfirmClear] = useState(false);
  const endRef = useRef<HTMLDivElement>(null);

  const history = [...(messages.data?.items ?? [])].reverse();
  useEffect(() => endRef.current?.scrollIntoView?.({ block: 'end' }), [history.length, last]);

  const send = (body: { message?: string; intent?: StaffIntent }) =>
    chat.mutate(body, {
      onSuccess: (reply) => {
        setLast(reply);
        if (body.message && !body.intent) setText('');
      },
      onError: (error) => {
        const apiError = toApiError(error);
        if (apiError.code === 'CONSENT_REQUIRED' || apiError.code === 'AI_DISABLED') void client.invalidateQueries({ queryKey: pulsyKeys.usage });
        toast.error(apiError.message ?? t('errors.generic'));
      },
    });

  const ask = (intent: StaffIntent) => send({ intent, message: t(`pulsy.intents.${intent}`) });
  const submit = () => {
    const message = text.trim();
    if (message) send({ message });
  };

  if (usage.isLoading || messages.isLoading) return <PageSkeleton variant="list" />;
  const u = usage.data;
  const aiReady = !!u?.planEnabled && !!u?.consentGiven;

  return (
    <div className="pp-page">
      <PageHeader
        title={t('pulsy.title')}
        subtitle={t('pulsy.subtitle')}
        actions={
          history.length > 0 && (
            <Button icon={<DeleteOutlined />} onClick={() => setConfirmClear(true)}>
              {t('pulsy.clear')}
            </Button>
          )
        }
      />

      <div className="pp-pulsy-chips" role="group" aria-label={t('pulsy.quickLabel')}>
        {INTENTS[role].map((intent) => (
          <Button key={intent} shape="round" disabled={chat.isPending} onClick={() => ask(intent)}>
            {t(`pulsy.intents.${intent}`)}
          </Button>
        ))}
      </div>

      <div className="pp-pulsy-chat" aria-live="polite">
        {history.length === 0 && (
          <PulsyBubble from="BUDDY">
            <p className="pp-pulsy-bubble__text">{t(`pulsy.welcome.${role}`)}</p>
          </PulsyBubble>
        )}
        {history.map((m, i) => {
          const isLast = i === history.length - 1 && m.sender === 'BUDDY' && last && m.content === last.reply;
          return (
            <PulsyBubble key={m.id} from={m.sender === 'STAFF' ? 'STAFF' : 'BUDDY'}>
              <p className="pp-pulsy-bubble__text">{m.sender === 'STAFF' && /^[A-Z_]+$/.test(m.content ?? '') ? t(`pulsy.intents.${m.content}`, { defaultValue: m.content }) : m.content}</p>
              {isLast && <PulsyActions actions={last.actions} />}
              {isLast && last.draft && <PulsyDraft draft={last.draft} />}
            </PulsyBubble>
          );
        })}
        {chat.isPending && (
          <PulsyBubble from="BUDDY">
            <p className="pp-pulsy-bubble__text pp-muted">{t('pulsy.thinking')}</p>
          </PulsyBubble>
        )}
        <div ref={endRef} />
      </div>

      <div className="pp-pulsy-composer">
        {!u?.planEnabled ? (
          <p className="pp-pulsy-note">{t('pulsy.planOff')}</p>
        ) : !u.consentGiven ? (
          <div className="pp-pulsy-consent">
            <p>
              <strong>{t('pulsy.consent.title')}</strong>
            </p>
            <p>{t('pulsy.consent.body')}</p>
            <Button type="primary" loading={consent.isPending} onClick={() => consent.mutate(true)} style={{ alignSelf: 'flex-start' }}>
              {t('pulsy.consent.agree')}
            </Button>
          </div>
        ) : (
          <>
            <form
              className="pp-pulsy-composer__form"
              onSubmit={(e) => {
                e.preventDefault();
                submit();
              }}
            >
              <Input.TextArea
                value={text}
                onChange={(e) => setText(e.target.value)}
                onPressEnter={(e) => {
                  if (!e.shiftKey) {
                    e.preventDefault();
                    submit();
                  }
                }}
                maxLength={MAX_CHARS}
                autoSize={{ minRows: 1, maxRows: 5 }}
                placeholder={t('pulsy.placeholder')}
                aria-label={t('pulsy.placeholder')}
                disabled={u.remaining === 0}
              />
              <Button type="primary" htmlType="submit" icon={<SendOutlined />} loading={chat.isPending} disabled={!text.trim() || u.remaining === 0}>
                {t('pulsy.send')}
              </Button>
            </form>
            <p className="pp-pulsy-meter">
              {u.remaining === 0
                ? t('pulsy.limitReached')
                : t('pulsy.meter', { remaining: formatNumber(u.remaining ?? 0), limit: formatNumber(u.limit ?? 0), count: u.remaining ?? 0 })}{' '}
              {t('pulsy.privacy')}
            </p>
            <Button type="link" size="small" style={{ alignSelf: 'flex-start', paddingInline: 0 }} onClick={() => consent.mutate(false)}>
              {t('pulsy.consent.withdraw')}
            </Button>
          </>
        )}
        {!aiReady && <p className="pp-pulsy-meter">{t('pulsy.quickStillWork')}</p>}
      </div>

      <ConfirmDangerModal
        open={confirmClear}
        title={t('pulsy.clearTitle')}
        consequences={[t('pulsy.clearBody')]}
        confirmText={t('pulsy.clear')}
        loading={clear.isPending}
        onConfirm={() =>
          clear.mutate(undefined, {
            onSuccess: () => {
              setConfirmClear(false);
              setLast(null);
            },
          })
        }
        onCancel={() => setConfirmClear(false)}
      />
    </div>
  );
};

export { StaffPulsyPage };
export default StaffPulsyPage;
