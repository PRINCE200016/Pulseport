package com.pulseport.notification;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.push.PushLinks;
import com.pulseport.push.PushMessage;
import com.pulseport.push.PushService;
import com.pulseport.notification.dto.NotificationDto;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

/**
 * In-app notifications (spec Appendix C, M4.1). A notification is created at most once per user
 * and ref_key; when it asks for an email, the email is sent only if the notification is new and
 * only after the surrounding transaction commits. Recipients always read their own notifications.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final PushService pushService;
    private final Clock clock;

    /**
     * Creates the notification unless {@code refKey} was already used for this user. Joins the
     * caller's transaction so it commits or rolls back with the business change.
     *
     * @return true if it was created now
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public boolean notify(User recipient, NotificationType type, String title, String message, String refKey, boolean withEmail) {
        int inserted = notificationRepository.insertIfAbsent(recipient.getGymId(), recipient.getBranchId(), recipient.getId(),
                type.name(), title, message, refKey, (withEmail ? Notification.Channel.BOTH : Notification.Channel.IN_APP).name(),
                Instant.now(clock));
        if (inserted == 1 && withEmail && recipient.getEmail() != null) {
            String email = recipient.getEmail();
            afterCommit(() -> emailService.sendNotification(email, title, message));
        }
        if (inserted == 1 && PushLinks.PUSHED.contains(type) && pushService.enabled()) {
            Long userId = recipient.getId();
            PushMessage push = new PushMessage(title, message, type.name(), PushLinks.link(type, recipient.getRole()));
            afterCommit(() -> pushService.send(userId, push));
        }
        return inserted == 1;
    }

    /** The gym owner, if the gym has one. @return true if a notification was created now */
    @Transactional(propagation = Propagation.REQUIRED)
    public boolean notifyOwner(Long gymId, NotificationType type, String title, String message, String refKey, boolean withEmail) {
        return userRepository.findByGymIdAndRole(gymId, Role.GYM_OWNER)
                .map(owner -> notify(owner, type, title, message, refKey, withEmail))
                .orElse(false);
    }

    /** Active Branch Admins of the branch and the gym owner, in-app only. */
    @Transactional(propagation = Propagation.REQUIRED)
    public void notifyBranchStaff(Long gymId, Long branchId, NotificationType type, String title, String message, String refKey) {
        for (User admin : userRepository.findByGymIdAndBranchIdAndRoleAndStatus(gymId, branchId, Role.BRANCH_ADMIN, "ACTIVE")) {
            notify(admin, type, title, message, refKey, false);
        }
        notifyOwner(gymId, type, title, message, refKey, false);
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationDto> mine(boolean unreadOnly, Pageable pageable) {
        Long userId = TenantContext.getUserId();
        Pageable newestFirst = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        Page<Notification> page = unreadOnly ? notificationRepository.findByUserIdAndReadFalse(userId, newestFirst)
                : notificationRepository.findByUserId(userId, newestFirst);
        return PageResponse.from(page, page.getContent().stream().map(NotificationDto::from).toList());
    }

    @Transactional(readOnly = true)
    public long unreadCount() {
        return unreadCount(TenantContext.getUserId());
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        return notificationRepository.countByUserIdAndReadFalse(userId);
    }

    @Transactional
    public NotificationDto markRead(Long id) {
        Notification notification = notificationRepository.findById(id)
                .filter(n -> Objects.equals(n.getUserId(), TenantContext.getUserId()))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Notification not found"));
        if (!Boolean.TRUE.equals(notification.getRead())) {
            notification.setRead(true);
            notification.setReadAt(Instant.now(clock));
            notificationRepository.save(notification);
        }
        return NotificationDto.from(notification);
    }

    @Transactional
    public int markAllRead() {
        return notificationRepository.markAllRead(TenantContext.getUserId(), Instant.now(clock));
    }

    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
