package dev.labflow;

import java.util.Set;

public enum SampleStatus {
    RECEIVED, IN_REVIEW, APPROVED, REJECTED;

    Set<SampleStatus> next() {
        return switch (this) {
            case RECEIVED -> Set.of(IN_REVIEW);
            case IN_REVIEW -> Set.of(APPROVED, REJECTED);
            case APPROVED, REJECTED -> Set.of();
        };
    }
}
