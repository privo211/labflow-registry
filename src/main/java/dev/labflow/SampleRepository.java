package dev.labflow;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface SampleRepository extends JpaRepository<LabSample, Long> {
    Optional<LabSample> findBySampleCode(String code);
    List<LabSample> findBySampleCodeIn(Collection<String> codes);
    Page<LabSample> findByStatus(SampleStatus status, Pageable pageable);

    interface StatusCount {
        SampleStatus getStatus();
        long getTotal();
    }

    @Query("select s.status as status, count(s) as total from LabSample s group by s.status")
    List<StatusCount> countByStatus();
}
