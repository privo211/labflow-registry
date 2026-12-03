package dev.labflow;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "lab_sample")
class LabSample {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(nullable = false, length = 32)
    String sampleCode;
    @Column(nullable = false, length = 32)
    String lotCode;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    SampleStatus status;
    @Version
    long version;
    @Column(nullable = false)
    LocalDateTime receivedAtUtc;

    protected LabSample() {}

    LabSample(String sampleCode, String lotCode, LocalDateTime now) {
        this.sampleCode = sampleCode;
        this.lotCode = lotCode;
        this.status = SampleStatus.RECEIVED;
        this.receivedAtUtc = now;
    }
}
