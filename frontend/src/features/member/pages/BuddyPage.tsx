import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { Button, Input } from 'antd';
import { DeleteOutlined, SendOutlined } from '@ant-design/icons';
import { useInfiniteQuery, useMutation, useQueryClient, type InfiniteData } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Page } from '../../../api/http';
import { toApiError } from '../../../api/errors';
import { toast } from '../../../app/navigation';
import { EmptyState, PageHeader, PageSkeleton } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { ConfirmDangerModal } from '../../../components/ui/controls';
import {
  buddyNameOf,
  meKeys,
  useBuddyUsage,
  useProfile,
  useSaveSettings,
  type BuddyChatResponse,
  type BuddyLogProposal,
  type BuddyMessageDto,
  type BuddyUsageDto,
} from '../api';
import { BuddyMark, ChatBubble, ProposalCard, TypingBubble, UsageMeter } from '../components/Buddy';
import { useOnline } from '../hooks';
import '../member.css';

const PAGE_SIZE = 20;
const MAX_CHARS = 1000;

/** A history row, or a reply from this session that may carry a proposal (history never does). */
type ChatMessage = BuddyMessageDto & { proposal?: BuddyLogProposal; fallback?: boolean };
type History = InfiniteData<Page<ChatMessage>, number>;

const QuickLog = () => {
  const { t } = useTranslation();
  return (
    <Link to="/app/log" className="pp-pulse-button pp-pressable">
      {t('member.buddy.quickLog')}
    </Link>
  );
};

/** Plan without Pulse Buddy: a calm card, no upsell (Design.md 8.7). */
const Unavailable = () => {
  const { t } = useTranslation();
  return (
    <div className="pp-buddy-soon">
      <BuddyMark size={64} />
      <p className="pp-buddy-soon__text">{t('member.buddy.unavailable')}</p>
      <QuickLog />
    </div>
  );
};

/** AI consent missing: what is processed and by whom, then turn it on (Design.md 8.7). */
const ConsentGate = ({ name }: { name: string }) => {
  const { t } = useTranslation();
  const client = useQueryClient();
  const save = useSaveSettings();
  const turnOn = () =>
    save.mutate(
      { aiConsent: true },
      {
        onSuccess: () => void client.invalidateQueries({ queryKey: meKeys.buddyUsage }),
        onError: (error) => toast.error(toApiError(error).message ?? t('errors.generic')),
      },
    );
  return (
    <section className="pp-member-card pp-consent" aria-labelledby="pp-ai-consent-title">
      <div className="pp-buddy-card__head">
        <BuddyMark />
        <h2 id="pp-ai-consent-title" className="pp-member-card__title">
          {t('member.buddy.consentTitle', { name })}
        </h2>
      </div>
      <p className="pp-consent__text">{t('member.settings.aiConsentHint')}</p>
      <div className="pp-consent__actions">
        <Button type="primary" size="large" loading={save.isPending} onClick={turnOn}>
          {t('member.buddy.turnOn')}
        </Button>
        <Link to="/app" className="pp-text-link pp-pressable">
          {t('member.consent.notNow')}
        </Link>
      </div>
    </section>
  );
};

/** Older pages load when the top of the list scrolls into view; the button does the same by tap. */
const useLoadOlder = (enabled: boolean, load: () => void) => {
  const ref = useRef<HTMLDivElement>(null);
  useEffect(() => {
    const node = ref.current;
    if (!enabled || !node || typeof IntersectionObserver === 'undefined') return;
    const observer = new IntersectionObserver((entries) => entries[0]?.isIntersecting && load());
    observer.observe(node);
    return () => observer.disconnect();
  }, [enabled, load]);
  return ref;
};

const Chat = ({ usage, name }: { usage: BuddyUsageDto; name: string }) => {
  const { t } = useTranslation();
  const client = useQueryClient();
  const online = useOnline();
  const [text, setText] = useState('');
  const [confirmClear, setConfirmClear] = useState(false);
  const [lastReply, setLastReply] = useState('');
  // AI_LIMIT_REACHED carries the limit template in the member's Buddy language
  const [limitText, setLimitText] = useState<string>();
  const endRef = useRef<HTMLDivElement>(null);
  const tempId = useRef(-1);

  const history = useInfiniteQuery({
    queryKey: meKeys.buddyMessages,
    queryFn: ({ pageParam }) => http.get<Page<ChatMessage>>('/me/buddy/messages', { page: pageParam, size: PAGE_SIZE }),
    initialPageParam: 0,
    getNextPageParam: (last) => (last.page + 1 < last.totalPages ? last.page + 1 : undefined),
    // Replies of this session live in the cache with their proposals; a refetch would drop them
    staleTime: Infinity,
  });

  // Newest first from the API; shown oldest at the top. Ids dedupe rows that moved between pages.
  const seen = new Set<number>();
  const messages = (history.data?.pages.flatMap((p) => p.items) ?? [])
    .filter((msg) => (msg.id == null || seen.has(msg.id) ? false : (seen.add(msg.id), true)))
    .reverse();

  const loadOlder = () => {
    if (history.hasNextPage && !history.isFetchingNextPage) void history.fetchNextPage();
  };
  const topRef = useLoadOlder(!!history.hasNextPage, loadOlder);

  const append = (...rows: ChatMessage[]) =>
    client.setQueryData<History>(meKeys.buddyMessages, (old) => {
      const pages = old?.pages ?? [{ items: [], page: 0, size: PAGE_SIZE, totalItems: 0, totalPages: 1 }];
      const [first, ...rest] = pages;
      return { pages: [{ ...first!, items: [...rows.reverse(), ...first!.items] }, ...rest], pageParams: old?.pageParams ?? [0] };
    });

  const setUsage = (patch: Partial<BuddyUsageDto>) => client.setQueryData<BuddyUsageDto>(meKeys.buddyUsage, (old) => ({ ...old, ...patch }));

  const send = useMutation({
    mutationFn: (message: string) => http.post<BuddyChatResponse>('/me/buddy/chat', { message }),
    onMutate: (message) => {
      append({ id: tempId.current--, sender: 'MEMBER', content: message, createdAt: new Date().toISOString() });
      setText('');
    },
    onSuccess: (reply) => {
      append({
        id: tempId.current--,
        sender: 'BUDDY',
        content: reply.reply,
        createdAt: new Date().toISOString(),
        proposal: reply.type === 'LOG_PROPOSAL' ? reply.proposal : undefined,
        fallback: reply.fallback,
      });
      setLastReply(reply.reply ?? '');
      const remaining = reply.remainingToday ?? 0;
      setUsage({ remaining, used: Math.max(0, (usage.limit ?? 0) - remaining) });
    },
    onError: (error, message) => {
      // The message did not go through (or the state changed): drop it and give the text back
      client.setQueryData<History>(meKeys.buddyMessages, (old) =>
        old && { ...old, pages: old.pages.map((p, i) => (i === 0 ? { ...p, items: p.items.filter((m) => !(m.id! < 0 && m.content === message && m.sender === 'MEMBER')) } : p)) },
      );
      setText(message);
      const apiError = toApiError(error);
      if (apiError.code === 'AI_LIMIT_REACHED') {
        setLimitText(apiError.message);
        return setUsage({ remaining: 0, used: usage.limit });
      }
      if (apiError.code === 'AI_DISABLED' || apiError.code === 'CONSENT_REQUIRED') {
        return void client.invalidateQueries({ queryKey: meKeys.buddyUsage });
      }
      toast.error(apiError.fieldErrors[0]?.message ?? apiError.message ?? t('errors.generic'));
    },
  });

  const clear = useMutation({
    mutationFn: () => http.delete('/me/buddy/messages'),
    onSuccess: () => {
      setConfirmClear(false);
      client.setQueryData<History>(meKeys.buddyMessages, { pages: [{ items: [], page: 0, size: PAGE_SIZE, totalItems: 0, totalPages: 1 }], pageParams: [0] });
      toast.success(t('member.buddy.cleared'));
    },
    onError: (error) => toast.error(toApiError(error).message ?? t('errors.generic')),
  });

  // Keep the newest message in view when one arrives
  const count = messages.length;
  useEffect(() => {
    endRef.current?.scrollIntoView?.({ block: 'end' });
  }, [count, send.isPending]);

  const remaining = usage.remaining ?? 0;
  const limitReached = remaining <= 0;
  const trimmed = text.trim();
  const submit = () => {
    if (trimmed && !limitReached && !send.isPending && online) send.mutate(trimmed);
  };

  return (
    <>
      <PageHeader
        title={name}
        subtitle={t('member.buddy.caption')}
        actions={
          messages.length > 0 && (
            <Button type="text" icon={<DeleteOutlined />} onClick={() => setConfirmClear(true)}>
              {t('member.buddy.clear')}
            </Button>
          )
        }
      />

      {history.isLoading ? (
        <PageSkeleton variant="detail" />
      ) : history.error ? (
        <QueryError error={history.error} onRetry={() => void history.refetch()} />
      ) : (
        <div className="pp-chat">
          <p className="pp-chat__kept">{t('member.buddy.kept')}</p>
          {history.hasNextPage && (
            <div ref={topRef} className="pp-chat__older">
              <Button type="text" loading={history.isFetchingNextPage} onClick={loadOlder}>
                {t('member.buddy.older')}
              </Button>
            </div>
          )}
          {messages.length === 0 && !send.isPending ? (
            <EmptyState title={t('member.buddy.empty', { name })} />
          ) : (
            <div className="pp-chat__list">
              {messages.map((msg) => (
                <ChatBubble
                  key={msg.id}
                  from={msg.sender ?? 'BUDDY'}
                  note={msg.fallback && <Link to="/app/log" className="pp-text-link">{t('member.buddy.openQuickLog')}</Link>}
                >
                  <p className="pp-chat-bubble__text">{msg.content}</p>
                  {msg.proposal && <ProposalCard proposal={msg.proposal} />}
                </ChatBubble>
              ))}
              {send.isPending && <TypingBubble label={t('member.buddy.typing', { name })} />}
            </div>
          )}
          {/* New replies are read out once; the list itself is not a live region (older pages load there) */}
          <p className="pp-visually-hidden" aria-live="polite">
            {lastReply}
          </p>
          <div ref={endRef} />
        </div>
      )}

      <div className="pp-chat-composer">
        <UsageMeter remaining={remaining} limit={usage.limit ?? 0} />
        {limitReached ? (
          <div className="pp-chat-composer__limit">
            {limitText ? (
              <ChatBubble from="BUDDY">
                <p className="pp-chat-bubble__text">{limitText}</p>
              </ChatBubble>
            ) : (
              <p className="pp-muted">{t('member.buddy.limitReached')}</p>
            )}
            <QuickLog />
          </div>
        ) : (
          <form
            className="pp-chat-composer__form"
            onSubmit={(e) => {
              e.preventDefault();
              submit();
            }}
          >
            <Input.TextArea
              value={text}
              maxLength={MAX_CHARS}
              showCount
              autoSize={{ minRows: 1, maxRows: 4 }}
              placeholder={t('member.buddy.placeholder')}
              aria-label={t('member.buddy.inputLabel', { name })}
              onChange={(e) => setText(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && !e.shiftKey) {
                  e.preventDefault();
                  submit();
                }
              }}
            />
            <Button
              type="primary"
              htmlType="submit"
              size="large"
              icon={<SendOutlined />}
              aria-label={t('member.buddy.send')}
              disabled={!trimmed || send.isPending || !online}
            />
          </form>
        )}
      </div>

      <ConfirmDangerModal
        open={confirmClear}
        title={t('member.buddy.clearTitle')}
        consequences={[t('member.buddy.clearBody')]}
        confirmText={t('member.buddy.clear')}
        loading={clear.isPending}
        onConfirm={() => clear.mutate()}
        onCancel={() => setConfirmClear(false)}
      />
    </>
  );
};

/** Pulse Buddy (Design.md 8.7): the plan flag and AI consent from /me/buddy/usage pick the screen. */
export const BuddyPage = () => {
  const { t } = useTranslation();
  const usage = useBuddyUsage();
  const name = buddyNameOf(useProfile().data);

  const body = usage.isLoading ? (
    <PageSkeleton variant="detail" />
  ) : usage.error || !usage.data ? (
    <QueryError error={usage.error} onRetry={() => void usage.refetch()} />
  ) : !usage.data.planEnabled ? (
    <Unavailable />
  ) : !usage.data.consentGiven ? (
    <ConsentGate name={name} />
  ) : null;

  return (
    <div className="pp-member-page pp-buddy">
      {body ? (
        <>
          <PageHeader title={t('member.buddy.title')} />
          {body}
        </>
      ) : (
        <Chat usage={usage.data!} name={name} />
      )}
    </div>
  );
};

export default BuddyPage;
