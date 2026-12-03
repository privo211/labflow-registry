package dev.labflow;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface EventRepository extends JpaRepository<SampleEvent, Long> {
    List<SampleEvent> findBySampleIdOrderBySampleVersion(long sampleId);
}
