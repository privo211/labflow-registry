package dev.labflow;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "sample_event")
class SampleEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sample_id", nullable = false)
    LabSample sample;
    @Column(nullable = false)
    long sampleVersion;
    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    SampleStatus fromStatus;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    SampleStatus toStatus;
    @Column(nullable = false, length = 200)
    String reason;
    @Column(nullable = false)
    LocalDateTime recordedAtUtc;

    protected SampleEvent() {}

    SampleEvent(LabSample sample, SampleStatus prior, String reason, LocalDateTime now) {
        this.sample = sample;
        this.sampleVersion = sample.version;
        this.fromStatus = prior;
        this.toStatus = sample.status;
        this.reason = reason;
        this.recordedAtUtc = now;
    }
}
