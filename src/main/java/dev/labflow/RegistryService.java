package dev.labflow;

import static dev.labflow.RegistryApi.*;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
class RegistryService {
    private final SampleRepository samples;
    private final EventRepository events;
    private final Clock clock;

    RegistryService(SampleRepository samples, EventRepository events, Clock clock) {
        this.samples = samples;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public SampleView create(Intake input) {
        String code = normalize(input.sampleCode());
        if (samples.findBySampleCode(code).isPresent()) {
            throw conflict("The sample code already exists.");
        }
        return view(insert(code, normalize(input.lotCode()), "Sample registered"));
    }

    @Transactional
    public ImportResult importSamples(List<Intake> input) {
        var incoming = new LinkedHashMap<String, String>();
        for (Intake row : input) {
            String code = normalize(row.sampleCode());
            if (incoming.putIfAbsent(code, normalize(row.lotCode())) != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Each sample code may appear once per batch.");
            }
        }
        var existing = samples.findBySampleCodeIn(incoming.keySet()).stream()
            .collect(Collectors.toMap(s -> s.sampleCode, Function.identity()));
        for (var entry : incoming.entrySet()) {
            LabSample current = existing.get(entry.getKey());
            if (current != null && !current.lotCode.equals(entry.getValue())) {
                throw conflict("An existing sample was assigned to a different lot; batch not applied.");
            }
        }
        int created = 0;
        for (var entry : incoming.entrySet()) {
            if (!existing.containsKey(entry.getKey())) {
                insert(entry.getKey(), entry.getValue(), "Sample imported");
                created++;
            }
        }
        return new ImportResult(created, incoming.size() - created);
    }

    @Transactional
    public SampleView advance(String code, Change change) {
        LabSample sample = require(code);
        if (sample.version != change.expectedVersion()) {
            throw conflict("Sample changed since it was read; refresh before retrying.");
        }
        var prior = sample.status;
        if (!prior.next().contains(change.status())) {
            throw conflict("The requested status transition is not permitted.");
        }
        sample.status = change.status();
        // Flush first so the history row records the version Hibernate actually stores.
        samples.flush();
        events.save(new SampleEvent(sample, prior, change.reason().strip(), LocalDateTime.now(clock)));
        return view(sample);
    }

    public SampleView get(String code) {
        return view(require(code));
    }

    public SamplePage list(SampleStatus status, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by("id"));
        var result = status == null ? samples.findAll(pageable) : samples.findByStatus(status, pageable);
        return new SamplePage(result.map(RegistryService::view).getContent(), page, size,
                              result.getTotalElements());
    }

    public List<EventView> history(String code) {
        return events.findBySampleIdOrderBySampleVersion(require(code).id).stream()
            .map(e -> new EventView(e.sampleVersion, e.fromStatus, e.toStatus, e.reason, e.recordedAtUtc))
            .toList();
    }

    public Map<SampleStatus, Long> report() {
        var counts = new EnumMap<SampleStatus, Long>(SampleStatus.class);
        for (var status : SampleStatus.values()) counts.put(status, 0L);
        samples.countByStatus().forEach(row -> counts.put(row.getStatus(), row.getTotal()));
        return counts;
    }

    private LabSample insert(String code, String lot, String reason) {
        var now = LocalDateTime.now(clock);
        var sample = samples.save(new LabSample(code, lot, now));
        events.save(new SampleEvent(sample, null, reason, now));
        return sample;
    }

    private LabSample require(String code) {
        return samples.findBySampleCode(normalize(code))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sample not found."));
    }

    private static String normalize(String code) {
        return code.toUpperCase(Locale.ROOT);
    }

    private static SampleView view(LabSample sample) {
        return new SampleView(sample.sampleCode, sample.lotCode, sample.status, sample.version,
                              sample.receivedAtUtc);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
