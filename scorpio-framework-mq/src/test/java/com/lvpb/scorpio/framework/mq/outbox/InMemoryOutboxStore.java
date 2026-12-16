package com.lvpb.scorpio.framework.mq.outbox;

import com.lvpb.scorpio.framework.core.context.TenantContext;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * 仅测试使用的内存账本。不是生产 Bean。
 */
public class InMemoryOutboxStore implements OutboxStore, OutboxAdminStore {

    private final Object lock = new Object();
    private final AtomicLong ids = new AtomicLong();
    private final Map<Long, OutboxRecord> rows = new LinkedHashMap<>();
    private final Map<EventKey, OutboxRecord> byEvent = new LinkedHashMap<>();
    private final Map<SeqKey, Long> sequences = new LinkedHashMap<>();
    private int renewBudget = Integer.MAX_VALUE;
    private boolean markObserved;
    private Long tenantAtMark;

    /**
     * 接下来允许成功续租的次数。用尽后返回 false，且不改行。
     *
     * @param times 次数
     */
    void allowRenewals(int times) {
        synchronized (lock) {
            this.renewBudget = times;
        }
    }

    boolean markObserved() {
        synchronized (lock) {
            return markObserved;
        }
    }

    Long tenantAtMark() {
        synchronized (lock) {
            return tenantAtMark;
        }
    }

    public int size() {
        synchronized (lock) {
            return rows.size();
        }
    }

    @Override
    public void insert(OutboxRecord record) {
        synchronized (lock) {
            EventKey key = new EventKey(record.getTenantId(), record.getEventId());
            if (record.getEventId() != null && byEvent.containsKey(key)) {
                return;
            }
            if (record.getId() == null) {
                record.setId(ids.incrementAndGet());
            }
            if (record.getDeliveryStatus() == null) {
                record.setDeliveryStatus(OutboxStatus.PENDING);
            }
            if (record.getRetryCount() == null) {
                record.setRetryCount(0);
            }
            rows.put(record.getId(), record);
            if (record.getEventId() != null) {
                byEvent.put(key, record);
            }
        }
    }

    @Override
    public void insertBatch(List<OutboxRecord> records) {
        for (OutboxRecord record : records) {
            insert(record);
        }
    }

    @Override
    public long nextSequence(Long tenantId, String aggregateType, Long aggregateId) {
        synchronized (lock) {
            SeqKey key = new SeqKey(tenantId, aggregateType, aggregateId);
            long next = sequences.getOrDefault(key, 0L) + 1L;
            sequences.put(key, next);
            return next;
        }
    }

    @Override
    public List<OutboxRecord> claimBatch(String owner, int limit, Duration lease) {
        synchronized (lock) {
            LocalDateTime now = LocalDateTime.now();
            List<OutboxRecord> eligible = rows.values().stream()
                    .filter(row -> claimable(row, now, lease))
                    .filter(row -> !blocked(row))
                    .sorted(Comparator
                            .comparing(OutboxRecord::getAggregateSequence, Comparator.nullsLast(Long::compareTo))
                            .thenComparing(OutboxRecord::getId, Comparator.nullsLast(Long::compareTo)))
                    .limit(Math.max(limit, 0))
                    .toList();
            List<OutboxRecord> claimed = new ArrayList<>();
            for (OutboxRecord row : eligible) {
                row.setDeliveryStatus(OutboxStatus.PROCESSING);
                row.setLockOwner(owner);
                row.setLockTime(now);
                claimed.add(row);
            }
            return claimed;
        }
    }

    @Override
    public boolean markDelivered(Long id, String owner) {
        synchronized (lock) {
            markObserved = true;
            tenantAtMark = TenantContext.getTenantId();
            OutboxRecord row = rows.get(id);
            if (!holds(row, owner)) {
                return false;
            }
            row.setDeliveryStatus(OutboxStatus.DELIVERED);
            row.setDeliveredTime(LocalDateTime.now());
            row.setLockOwner(null);
            row.setLockTime(null);
            return true;
        }
    }

    @Override
    public boolean markRetry(Long id, String owner, int retryCount, LocalDateTime nextRetryTime, String errorType) {
        synchronized (lock) {
            OutboxRecord row = rows.get(id);
            if (!holds(row, owner)) {
                return false;
            }
            row.setDeliveryStatus(OutboxStatus.FAILED);
            row.setRetryCount(retryCount);
            row.setNextRetryTime(nextRetryTime);
            row.setLastError(errorType);
            row.setLockOwner(null);
            row.setLockTime(null);
            return true;
        }
    }

    @Override
    public boolean markDead(Long id, String owner, int retryCount, String errorType) {
        synchronized (lock) {
            OutboxRecord row = rows.get(id);
            if (!holds(row, owner)) {
                return false;
            }
            row.setDeliveryStatus(OutboxStatus.DEAD);
            row.setRetryCount(retryCount);
            row.setLastError(errorType);
            row.setLockOwner(null);
            row.setLockTime(null);
            return true;
        }
    }

    @Override
    public boolean renewLease(Long id, String owner, Duration lease) {
        synchronized (lock) {
            if (renewBudget <= 0) {
                return false;
            }
            OutboxRecord row = rows.get(id);
            if (!holds(row, owner) || lease == null || lease.isNegative()) {
                return false;
            }
            renewBudget--;
            row.setLockTime(LocalDateTime.now());
            return true;
        }
    }

    @Override
    public int cleanupDelivered(LocalDateTime before, int limit) {
        synchronized (lock) {
            List<Long> ids = rows.values().stream()
                    .filter(row -> row.getDeliveryStatus() == OutboxStatus.DELIVERED)
                    .filter(row -> row.getDeliveredTime() != null && row.getDeliveredTime().isBefore(before))
                    .limit(Math.max(limit, 0))
                    .map(OutboxRecord::getId)
                    .toList();
            ids.forEach(id -> {
                OutboxRecord removed = rows.remove(id);
                if (removed != null && removed.getEventId() != null) {
                    byEvent.remove(new EventKey(removed.getTenantId(), removed.getEventId()));
                }
            });
            return ids.size();
        }
    }

    @Override
    public List<OutboxRecord> page(OutboxQuery query) {
        synchronized (lock) {
            List<OutboxRecord> matched = matched(query);
            int from = Math.max(0, (query.pageNo() - 1) * query.pageSize());
            if (from >= matched.size()) {
                return List.of();
            }
            int to = Math.min(matched.size(), from + query.pageSize());
            return matched.subList(from, to);
        }
    }

    @Override
    public long count(OutboxQuery query) {
        synchronized (lock) {
            return matched(query).size();
        }
    }

    @Override
    public Optional<OutboxRecord> findByEventId(Long tenantId, String eventId) {
        synchronized (lock) {
            return Optional.ofNullable(byEvent.get(new EventKey(tenantId, eventId)));
        }
    }

    @Override
    public boolean markPendingForRetry(Long tenantId, String eventId) {
        synchronized (lock) {
            OutboxRecord row = byEvent.get(new EventKey(tenantId, eventId));
            if (row == null) {
                return false;
            }
            if (row.getDeliveryStatus() != OutboxStatus.FAILED && row.getDeliveryStatus() != OutboxStatus.DEAD) {
                return false;
            }
            resetPending(row);
            return true;
        }
    }

    @Override
    public int replayDead(Long tenantId) {
        synchronized (lock) {
            int count = 0;
            for (OutboxRecord row : rows.values()) {
                if (Objects.equals(row.getTenantId(), tenantId) && row.getDeliveryStatus() == OutboxStatus.DEAD) {
                    resetPending(row);
                    count++;
                }
            }
            return count;
        }
    }

    @Override
    public OutboxMetrics metrics(Long tenantId) {
        synchronized (lock) {
            long pending = countStatus(tenantId, OutboxStatus.PENDING);
            long processing = countStatus(tenantId, OutboxStatus.PROCESSING);
            long failed = countStatus(tenantId, OutboxStatus.FAILED);
            long dead = countStatus(tenantId, OutboxStatus.DEAD);
            LocalDateTime start = LocalDate.now().atStartOfDay();
            LocalDateTime now = LocalDateTime.now();
            long oldest = rows.values().stream()
                    .filter(row -> Objects.equals(row.getTenantId(), tenantId))
                    .filter(row -> row.getDeliveryStatus() == OutboxStatus.PENDING
                            || row.getDeliveryStatus() == OutboxStatus.PROCESSING
                            || row.getDeliveryStatus() == OutboxStatus.FAILED)
                    .map(OutboxRecord::getAvailableAt)
                    .filter(Objects::nonNull)
                    .min(LocalDateTime::compareTo)
                    .map(time -> Math.max(0L, Duration.between(time, now).getSeconds()))
                    .orElse(0L);
            long deliveredToday = rows.values().stream()
                    .filter(row -> Objects.equals(row.getTenantId(), tenantId))
                    .filter(row -> row.getDeliveryStatus() == OutboxStatus.DELIVERED)
                    .filter(row -> row.getDeliveredTime() != null && !row.getDeliveredTime().isBefore(start))
                    .count();
            long failedToday = rows.values().stream()
                    .filter(row -> Objects.equals(row.getTenantId(), tenantId))
                    .filter(row -> row.getDeliveryStatus() == OutboxStatus.FAILED)
                    .filter(row -> row.getNextRetryTime() != null && !row.getNextRetryTime().isBefore(start))
                    .count();
            return new OutboxMetrics(pending, processing, failed, dead, oldest, deliveredToday, failedToday);
        }
    }

    private List<OutboxRecord> matched(OutboxQuery query) {
        return rows.values().stream()
                .filter(row -> Objects.equals(row.getTenantId(), query.tenantId()))
                .filter(row -> query.deliveryStatus() == null || row.getDeliveryStatus() == query.deliveryStatus())
                .filter(row -> query.eventType() == null || Objects.equals(row.getEventType(), query.eventType()))
                .filter(row -> query.aggregateType() == null
                        || Objects.equals(row.getAggregateType(), query.aggregateType()))
                .filter(row -> query.aggregateId() == null || Objects.equals(row.getAggregateId(), query.aggregateId()))
                .filter(row -> query.beginTime() == null
                        || (row.getAvailableAt() != null && !row.getAvailableAt().isBefore(query.beginTime())))
                .filter(row -> query.endTime() == null
                        || (row.getAvailableAt() != null && !row.getAvailableAt().isAfter(query.endTime())))
                .toList();
    }

    private long countStatus(Long tenantId, OutboxStatus status) {
        return rows.values().stream()
                .filter(row -> Objects.equals(row.getTenantId(), tenantId))
                .filter(row -> row.getDeliveryStatus() == status)
                .count();
    }

    private boolean claimable(OutboxRecord row, LocalDateTime now, Duration lease) {
        if (row.getAvailableAt() == null || row.getAvailableAt().isAfter(now)) {
            return false;
        }
        OutboxStatus status = row.getDeliveryStatus();
        if (status == OutboxStatus.PENDING) {
            return true;
        }
        if (status == OutboxStatus.FAILED) {
            return row.getNextRetryTime() == null || !row.getNextRetryTime().isAfter(now);
        }
        if (status == OutboxStatus.PROCESSING) {
            return lease != null && !lease.isNegative() && leaseExpired(row, now, lease);
        }
        return false;
    }

    private boolean leaseExpired(OutboxRecord row, LocalDateTime now, Duration lease) {
        if (row.getLockTime() == null) {
            return true;
        }
        return !row.getLockTime().plus(lease).isAfter(now);
    }

    private boolean blocked(OutboxRecord row) {
        if (row.getAggregateType() == null || row.getAggregateId() == null || row.getAggregateSequence() == null) {
            return false;
        }
        return rows.values().stream().anyMatch(other -> other != row
                && Objects.equals(other.getTenantId(), row.getTenantId())
                && Objects.equals(other.getAggregateType(), row.getAggregateType())
                && Objects.equals(other.getAggregateId(), row.getAggregateId())
                && other.getAggregateSequence() != null
                && other.getAggregateSequence() < row.getAggregateSequence()
                && other.getDeliveryStatus() != OutboxStatus.DELIVERED);
    }

    private boolean holds(OutboxRecord row, String owner) {
        return row != null
                && row.getDeliveryStatus() == OutboxStatus.PROCESSING
                && Objects.equals(row.getLockOwner(), owner);
    }

    private void resetPending(OutboxRecord row) {
        row.setDeliveryStatus(OutboxStatus.PENDING);
        row.setRetryCount(0);
        row.setNextRetryTime(null);
        row.setLastError(null);
        row.setLockOwner(null);
        row.setLockTime(null);
        row.setAvailableAt(LocalDateTime.now());
    }

    private record EventKey(Long tenantId, String eventId) {
    }

    private record SeqKey(Long tenantId, String aggregateType, Long aggregateId) {
    }
}
