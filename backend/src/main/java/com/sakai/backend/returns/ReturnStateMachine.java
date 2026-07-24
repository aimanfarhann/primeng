package com.sakai.backend.returns;

import com.sakai.backend.common.exception.ConflictException;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The single authority for return status changes:
 * REQUESTED → APPROVED → RECEIVED → REFUNDED; REQUESTED → REJECTED;
 * REQUESTED/APPROVED → CANCELLED. Illegal transitions are 409. Every change
 * writes a history row.
 */
@Service
public class ReturnStateMachine {

    private static final Map<ReturnStatus, Set<ReturnStatus>> ALLOWED = build();

    private final ReturnRequestRepository requestRepository;
    private final ReturnStatusHistoryRepository historyRepository;

    public ReturnStateMachine(ReturnRequestRepository requestRepository,
                              ReturnStatusHistoryRepository historyRepository) {
        this.requestRepository = requestRepository;
        this.historyRepository = historyRepository;
    }

    public boolean canTransition(ReturnStatus from, ReturnStatus to) {
        return ALLOWED.getOrDefault(from, Set.of()).contains(to);
    }

    public Set<ReturnStatus> allowedFrom(ReturnStatus from) {
        return ALLOWED.getOrDefault(from, Set.of());
    }

    @Transactional
    public ReturnRequest transition(ReturnRequest request, ReturnStatus target, String changedBy, String note) {
        ReturnStatus from = request.getStatus();
        if (!canTransition(from, target)) {
            throw new ConflictException("Cannot move a return from " + from + " to " + target);
        }
        request.applyStatus(target);
        requestRepository.save(request);
        historyRepository.save(new ReturnStatusHistory(request.getId(), from, target, changedBy, note));
        return request;
    }

    private static Map<ReturnStatus, Set<ReturnStatus>> build() {
        Map<ReturnStatus, Set<ReturnStatus>> map = new EnumMap<>(ReturnStatus.class);
        map.put(ReturnStatus.REQUESTED, EnumSet.of(ReturnStatus.APPROVED, ReturnStatus.REJECTED, ReturnStatus.CANCELLED));
        map.put(ReturnStatus.APPROVED, EnumSet.of(ReturnStatus.RECEIVED, ReturnStatus.CANCELLED));
        map.put(ReturnStatus.RECEIVED, EnumSet.of(ReturnStatus.REFUNDED));
        map.put(ReturnStatus.REJECTED, EnumSet.noneOf(ReturnStatus.class));
        map.put(ReturnStatus.REFUNDED, EnumSet.noneOf(ReturnStatus.class));
        map.put(ReturnStatus.CANCELLED, EnumSet.noneOf(ReturnStatus.class));
        return map;
    }
}
