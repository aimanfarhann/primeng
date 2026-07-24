package com.sakai.backend.returns;

import com.sakai.backend.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "return_status_history")
public class ReturnStatusHistory extends BaseEntity {

    @Column(name = "return_request_id", nullable = false)
    private UUID returnRequestId;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 16)
    private ReturnStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 16)
    private ReturnStatus toStatus;

    @Column(name = "changed_by")
    private String changedBy;

    @Column(columnDefinition = "text")
    private String note;

    protected ReturnStatusHistory() {
    }

    public ReturnStatusHistory(UUID returnRequestId, ReturnStatus fromStatus, ReturnStatus toStatus,
                               String changedBy, String note) {
        this.returnRequestId = returnRequestId;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.changedBy = changedBy;
        this.note = note;
    }

    public ReturnStatus getFromStatus() {
        return fromStatus;
    }

    public ReturnStatus getToStatus() {
        return toStatus;
    }

    public String getChangedBy() {
        return changedBy;
    }

    public String getNote() {
        return note;
    }
}
