import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { App, Button, Dropdown, Input } from 'antd';
import { MoreOutlined, SendOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { useQueryClient } from '@tanstack/react-query';
import { toApiError } from '../../../api/errors';
import { toast } from '../../../app/navigation';
import { PageSkeleton } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { useSaveSettings } from '../api';
import {
  buddyKeys,
  saveProposal,
  useBuddyMessages,
  useBuddyUsage,
  useClearChat,
  useInvalidateLogs,
  useSendChat,
  type BuddyProposal,
} from '../buddyApi';
import { BuddyAvatar, ChatBubble, ProposalCard, UsageMeter } from '../components/Buddy';
import { ConsentSheet } from '../components/Consent';
import '../member.css';

/** A message shown in this visit; proposals and fallbacks live only here (history keeps text). */
interface LocalMessage {
  key: string;
  from: 'MEMBER' | 'BUDDY';
  text: string;
  proposal?: BuddyProposal;
  proposalState?: 'open' | 'saved' | 'dismissed';
  quickLog?: boolean;
}

const SUGGESTIONS = ['logWorkout', 'motivate', 'week'] as const;

const QuickLogLink = () => {
  const { t } = useTranslation();
  return (
    <Link to="/app/log" className="pp-pulse-button pp-pressable pp-chat-quicklog">
      {t('member.buddy.openQuickLog')}
    </Link>
  );
};

/** Pulse Buddy chat (Design.md 8.7 reference, spec 9.9): consent, plan, limit and provider states. */
export const BuddyPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const client = useQueryClient();
  const { modal } = App.useApp();
  const usage = useBuddyUsage();
  const ready = !!usage.data?.aiEnabled && !!usage.data?.consentGiven;
  const history = useBuddyMessages(ready);
  const send = useSendChat();
  const clear = useClearChat();
  const enableAi = useSaveSettings();
  const invalidateLogs = useInvalidateLogs();
  const [local, setLocal] = useState<LocalMessage[]>([]);
  const [text, setText] = useState('');
  const [limited, setLimited] = useState(false);
  const [savingKey, setSavingKey] = useState<string | null>(null);
  const [consentRetry, setConsentRetry] = useState<{ key: string; proposal: BuddyProposal } | null>(null);
  const endRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    endRef.current?.scrollIntoView?.({ block: 'end' });
  }, [local.length, send.isPending, history.data?.pages.length === 1 && history.isSuccess]);

  if (usage.isLoading) return <PageSkeleton variant="detail" />;
  if (usage.error || !usage.data) return <QueryError error={usage.error} onRetry={() => void usage.refetch()} />;
  const u = usage.data;
  const name = u.buddyName ?? 'Pulsy';
  const add = (m: Omit<LocalMessage, 'key'>) => setLocal((list) => [...list, { ...m, key: `${Date.now()}-${list.length}` }]);
  const remaining = limited ? 0 : u.remaining ?? 0;
  const maxChars = u.maxMessageChars ?? 1000;

  const header = (
    <header className="pp-chat-head">
      <BuddyAvatar size="lg" />
      <div className="pp-chat-head__text">
        <h1 className="pp-chat-head__name">{name}</h1>
        <p className="pp-chat-head__caption">{t('member.buddy.caption')}</p>
      </div>
      {ready && (
        <Dropdown
          trigger={['click']}
          menu={{
            items: [
              { key: 'clear', label: t('member.buddy.clear'), danger: true },
              { key: 'settings', label: t('member.buddy.settings') },
            ],
            onClick: ({ key }) =>
              key === 'settings'
                ? navigate('/app/me/settings')
                : modal.confirm({
                    title: t('member.buddy.clearTitle'),
                    content: t('member.buddy.clearBody'),
                    okText: t('member.buddy.clear'),
                    okButtonProps: { danger: true },
                    cancelText: t('common.cancel'),
                    onOk: () =>
                      clear.mutateAsync().then(
                        () => {
                          setLocal([]);
                          toast.success(t('member.buddy.cleared'));
                        },
                        (error) => toast.error(toApiError(error).message ?? t('errors.generic')),
                      ),
                  }),
          }}
        >
          <Button type="text" icon={<MoreOutlined />} aria-label={t('member.buddy.more')} className="pp-chat-head__more" />
        </Dropdown>
      )}
    </header>
  );

  if (!u.aiEnabled) {
    return (
      <div className="pp-member-page">
        {header}
        <section className="pp-member-card pp-buddy-info">
          <p className="pp-buddy-info__text">{t('member.buddy.disabled')}</p>
          <Link to="/app/log" className="pp-pulse-button pp-pressable">
            {t('member.home.logToday')}
          </Link>
        </section>
      </div>
    );
  }

  if (!u.consentGiven) {
    const turnOn = () =>
      enableAi.mutate(
        { aiConsent: true },
        {
          onSuccess: () => void client.invalidateQueries({ queryKey: buddyKeys.usage }),
          onError: (error) => toast.error(toApiError(error).message ?? t('errors.generic')),
        },
      );
    return (
      <div className="pp-member-page">
        {header}
        <section className="pp-member-card pp-consent" aria-labelledby="pp-ai-consent-title">
          <h2 id="pp-ai-consent-title" className="pp-member-card__title">
            {t('member.buddy.consent.title', { name })}
          </h2>
          <p className="pp-consent__text">{t('member.buddy.consent.body')}</p>
          <p className="pp-consent__text pp-muted">{t('member.buddy.consent.privacy')}</p>
          <div className="pp-consent__actions">
            <Button type="primary" size="large" loading={enableAi.isPending} onClick={turnOn}>
              {t('member.buddy.consent.turnOn')}
            </Button>
            <Button type="text" size="large" onClick={() => navigate('/app')}>
              {t('member.consent.notNow')}
            </Button>
          </div>
        </section>
      </div>
    );
  }

  const submit = (message: string) => {
    const body = message.trim();
    if (!body || send.isPending || remaining === 0) return;
    add({ from: 'MEMBER', text: body });
    setText('');
    send.mutate(body, {
      onSuccess: (r) => {
        add({
          from: 'BUDDY',
          text: r.reply ?? '',
          proposal: r.type === 'LOG_PROPOSAL' ? r.proposal ?? undefined : undefined,
          proposalState: r.type === 'LOG_PROPOSAL' ? 'open' : undefined,
          quickLog: r.type === 'FALLBACK',
        });
        if (r.usage) client.setQueryData(buddyKeys.usage, r.usage);
      },
      onError: (error) => {
        const e = toApiError(error);
        if (e.code === 'AI_LIMIT_REACHED') {
          setLimited(true);
          add({ from: 'BUDDY', text: e.message ?? t('member.buddy.limitFallback'), quickLog: true });
        } else if (e.code === 'AI_DISABLED' || e.code === 'CONSENT_REQUIRED') {
          void usage.refetch();
        } else {
          setText(body);
          toast.error(e.fieldErrors[0]?.message ?? e.message ?? t('errors.generic'));
        }
      },
    });
  };

  const save = async (key: string, proposal: BuddyProposal) => {
    setSavingKey(key);
    try {
      const reaction = await saveProposal(proposal);
      setLocal((list) => list.map((m) => (m.key === key ? { ...m, proposalState: 'saved' } : m)));
      invalidateLogs();
      toast.success(reaction ?? t('member.log.saved'));
    } catch (error) {
      const e = toApiError(error);
      if (e.code === 'CONSENT_REQUIRED') setConsentRetry({ key, proposal });
      else toast.error(e.fieldErrors[0]?.message ?? e.message ?? t('errors.generic'));
    } finally {
      setSavingKey(null);
    }
  };

  const pages = history.data?.pages ?? [];
  const older = [...pages].reverse().flatMap((p) => p.items ?? []);
  const empty = !history.isLoading && older.length === 0 && local.length === 0;

  return (
    <div className="pp-member-page pp-chat">
      {header}
      <p className="pp-chat__retention">{t('member.buddy.retention')}</p>

      <div className="pp-chat__log" role="log" aria-live="polite" aria-label={t('member.buddy.logLabel', { name })}>
        {history.hasNextPage && (
          <Button type="link" className="pp-chat__older" loading={history.isFetchingNextPage} onClick={() => void history.fetchNextPage()}>
            {t('member.buddy.older')}
          </Button>
        )}
        {history.isLoading && <PageSkeleton variant="list" />}
        {history.error && <QueryError error={history.error} onRetry={() => void history.refetch()} />}
        {older.map((m) => (
          <ChatBubble key={`h${m.id}`} from={m.sender === 'MEMBER' ? 'MEMBER' : 'BUDDY'}>
            {m.content}
          </ChatBubble>
        ))}
        {local.map((m) => (
          <ChatBubble key={m.key} from={m.from}>
            {m.text}
            {m.proposal && m.proposalState === 'open' && (
              <ProposalCard
                proposal={m.proposal}
                saving={savingKey === m.key}
                onSave={(p) => void save(m.key, p)}
                onDismiss={() => setLocal((list) => list.map((x) => (x.key === m.key ? { ...x, proposalState: 'dismissed' } : x)))}
              />
            )}
            {m.proposalState === 'saved' && <p className="pp-proposal__done">{t('member.buddy.proposal.saved')}</p>}
            {m.quickLog && <QuickLogLink />}
          </ChatBubble>
        ))}
        {send.isPending && (
          <ChatBubble from="BUDDY">
            <span className="pp-typing" role="status" aria-label={t('member.buddy.typing', { name })}>
              <span />
              <span />
              <span />
            </span>
          </ChatBubble>
        )}
        <div ref={endRef} />
      </div>

      {empty && (
        <div className="pp-chat__suggestions" aria-label={t('member.buddy.suggestionsLabel')}>
          {SUGGESTIONS.map((s) => (
            <button key={s} type="button" className="pp-chip-button pp-pressable" onClick={() => submit(t(`member.buddy.suggest.${s}`))}>
              {t(`member.buddy.suggest.${s}`)}
            </button>
          ))}
        </div>
      )}

      <form
        className="pp-chat__composer"
        onSubmit={(e) => {
          e.preventDefault();
          submit(text);
        }}
      >
        <UsageMeter remaining={remaining} limit={u.limit ?? 0} />
        <div className="pp-chat__input-row">
          <Input.TextArea
            value={text}
            onChange={(e) => setText(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && !e.shiftKey) {
                e.preventDefault();
                submit(text);
              }
            }}
            autoSize={{ minRows: 1, maxRows: 4 }}
            maxLength={maxChars}
            disabled={remaining === 0}
            placeholder={remaining === 0 ? t('member.buddy.limitPlaceholder') : t('member.buddy.placeholder')}
            aria-label={t('member.buddy.inputLabel', { name })}
          />
          <Button
            type="primary"
            htmlType="submit"
            shape="circle"
            size="large"
            icon={<SendOutlined />}
            aria-label={t('member.buddy.send')}
            disabled={remaining === 0 || !text.trim()}
            loading={send.isPending}
          />
        </div>
      </form>

      <ConsentSheet
        open={!!consentRetry}
        onClose={() => setConsentRetry(null)}
        onEnabled={() => {
          if (consentRetry) void save(consentRetry.key, consentRetry.proposal);
          setConsentRetry(null);
        }}
      />
    </div>
  );
};

export default BuddyPage;
